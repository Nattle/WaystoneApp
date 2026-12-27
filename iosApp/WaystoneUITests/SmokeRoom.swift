import Foundation
import Network
import XCTest

// The UI test owns a loopback listener so standalone Xcode runs need no external room.
final class SmokeRoom {
    private let queue = DispatchQueue(label: "WaystoneUITests.room")
    private let listener: NWListener
    private let hello: Data
    private let accept: Data
    private var sessions: [NWConnection] = []
    private var connects = 0

    init() throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "smoke-room", withExtension: "json"))
        let packets = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
        hello = try JSONSerialization.data(withJSONObject: XCTUnwrap(packets["hello"]))
        accept = try JSONSerialization.data(withJSONObject: XCTUnwrap(packets["accept"]))
        let parameters = NWParameters.tcp
        parameters.requiredLocalEndpoint = .hostPort(host: "127.0.0.1", port: .any)
        let webSocket = NWProtocolWebSocket.Options()
        webSocket.autoReplyPing = true
        parameters.defaultProtocolStack.applicationProtocols.insert(webSocket, at: 0)
        listener = try NWListener(using: parameters)
    }

    func start() throws -> UInt16 {
        let ready = DispatchSemaphore(value: 0)
        listener.stateUpdateHandler = { state in
            if case .ready = state { ready.signal() }
        }
        listener.newConnectionHandler = { [weak self] connection in
            guard let self else { return }
            self.sessions.append(connection)
            connection.start(queue: self.queue)
            self.send(self.hello, to: connection)
            self.receive(connection)
        }
        listener.start(queue: queue)
        XCTAssertEqual(ready.wait(timeout: .now() + 5), .success)
        return try XCTUnwrap(listener.port?.rawValue)
    }

    private func send(_ data: Data, to connection: NWConnection) {
        let context = NWConnection.ContentContext(identifier: "packet", metadata: [
            NWProtocolWebSocket.Metadata(opcode: .text)
        ])
        connection.send(content: data, contentContext: context, isComplete: true, completion: .idempotent)
    }

    private func receive(_ connection: NWConnection) {
        connection.receiveMessage { [weak self] data, _, _, error in
            guard let self, error == nil, let data, !data.isEmpty else { return }
            do {
                let packets = try JSONSerialization.jsonObject(with: data) as? [[String: Any]]
                for packet in try XCTUnwrap(packets) where packet["cmd"] as? String == "Connect" {
                    XCTAssertEqual(packet["name"] as? String, "Smoke")
                    self.connects += 1
                    self.send(self.accept, to: connection)
                }
                self.receive(connection)
            } catch {
                XCTFail("Invalid client packet: \(error)")
            }
        }
    }

    func verify(_ count: Int) {
        queue.sync {
            XCTAssertEqual(sessions.count, count)
            XCTAssertEqual(connects, count)
        }
    }

    func disconnect() {
        verify(1)
        queue.sync { sessions.first?.forceCancel() }
    }

    func stop() {
        queue.sync {
            listener.cancel()
            sessions.forEach { $0.cancel() }
        }
    }
}

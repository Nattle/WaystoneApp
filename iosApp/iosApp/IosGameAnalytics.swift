import FirebaseAnalytics
import FirebaseCore
import FirebaseFirestore
import Foundation
import OSLog
import Shared

final class IosGameAnalytics: NSObject, GameLeaderboardRepository {
    private let firestore: Firestore? = FirebaseApp.app() == nil ? nil : Firestore.firestore()
    private let logger = Logger(
        subsystem: Bundle.main.bundleIdentifier ?? "dev.nattle.waystone",
        category: "FirebaseLeaderboard"
    )

    func recordGameStarted(gameId: String, runKey: String) {
        guard firestore != nil else { return }
        Analytics.logEvent("game_started", parameters: ["game_id": gameId, "run_key": runKey])
        logger.debug("Recorded anonymous game run for \(gameId, privacy: .public)")
    }

    func loadLeaderboard(
        completionHandler: @escaping (GameLeaderboardSnapshot?, Error?) -> Void
    ) {
        guard let firestore else {
            completionHandler(nil, NSError(domain: "dev.nattle.waystone.leaderboard", code: 2))
            return
        }
        firestore.collection("leaderboards").document("current").getDocument { [logger] snapshot, error in
            if let error {
                logger.error("Leaderboard read failed: \(error.localizedDescription, privacy: .public)")
                completionHandler(nil, error)
                return
            }

            guard let data = snapshot?.data() else {
                let error = NSError(
                    domain: "dev.nattle.waystone.leaderboard",
                    code: 1
                )
                logger.info("Leaderboard document is not available yet")
                completionHandler(nil, error)
                return
            }

            let games = (data["games"] as? [[String: Any]] ?? []).compactMap { game -> GameLeaderboardRecord? in
                guard
                    let gameId = game["game_id"] as? String,
                    let plays = Self.int64(game["plays"])
                else {
                    return nil
                }
                return GameLeaderboardRecord(gameId: gameId, plays: plays)
            }
            let updatedAtMillis = (data["updated_at"] as? Timestamp).map {
                KotlinLong(value: Int64($0.dateValue().timeIntervalSince1970 * 1_000))
            }

            logger.debug("Loaded \(games.count) leaderboard entries")
            completionHandler(
                GameLeaderboardSnapshot(updatedAtMillis: updatedAtMillis, games: games),
                nil
            )
        }
    }

    private static func int64(_ value: Any?) -> Int64? {
        if let number = value as? NSNumber {
            return number.int64Value
        }
        return value as? Int64
    }
}

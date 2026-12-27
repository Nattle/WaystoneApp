"""Exercise the pinned PackSanity host library and Lua bootstrap shipped together."""
import ctypes
from pathlib import Path
import subprocess
import sys
import unittest

ROOT = Path(__file__).resolve().parent.parent


class NativeLuaRuntimeTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        host = Path(subprocess.check_output(
            [sys.executable, ROOT / "scripts/stage-packsanity.py", "host"], text=True
        ).strip())
        suffix = "dylib" if sys.platform == "darwin" else "so"
        cls.library = host / "lib" / f"libpacksanity_lua_jni.{suffix}"
        cls.bootstrap = (host / "share/packsanity/host.lua").read_text()
        cls.api = ctypes.CDLL(str(cls.library))
        cls.api.packsanity_lua_create.argtypes = [ctypes.c_int64, ctypes.c_int64]
        cls.api.packsanity_lua_create.restype = ctypes.c_void_p
        cls.api.packsanity_lua_execute.argtypes = [ctypes.c_void_p, ctypes.c_char_p, ctypes.c_char_p, ctypes.POINTER(ctypes.c_void_p)]
        cls.api.packsanity_lua_register_module.argtypes = [ctypes.c_void_p, ctypes.c_char_p, ctypes.c_char_p, ctypes.c_char_p, ctypes.POINTER(ctypes.c_void_p)]
        cls.api.packsanity_lua_close.argtypes = [ctypes.c_void_p]
        cls.api.packsanity_lua_free_string.argtypes = [ctypes.c_void_p]

    def setUp(self):
        self.state = self.api.packsanity_lua_create(16 * 1024 * 1024, 100_000)
        self.assertTrue(self.state)

    def tearDown(self):
        self.api.packsanity_lua_close(self.state)

    def execute(self, source):
        error = ctypes.c_void_p()
        result = self.api.packsanity_lua_execute(self.state, source.encode(), b"@native-036-test.lua", ctypes.byref(error))
        message = ctypes.string_at(error).decode(errors="replace") if error.value else ""
        if error.value:
            self.api.packsanity_lua_free_string(error)
        return result, message

    def test_budget_escape_boundaries_in_subprocess(self):
        child = r"""
import ctypes, sys
api = ctypes.CDLL(sys.argv[1])
api.packsanity_lua_create.argtypes = [ctypes.c_int64, ctypes.c_int64]
api.packsanity_lua_create.restype = ctypes.c_void_p
api.packsanity_lua_execute.argtypes = [ctypes.c_void_p, ctypes.c_char_p, ctypes.c_char_p, ctypes.POINTER(ctypes.c_void_p)]
api.packsanity_lua_begin_refresh.argtypes = [ctypes.c_void_p, ctypes.c_int64]
api.packsanity_lua_close.argtypes = [ctypes.c_void_p]
s = api.packsanity_lua_create(16777216, 100000)
if sys.argv[3] == 'refresh': api.packsanity_lua_begin_refresh(s, 20000)
e = ctypes.c_void_p()
r = api.packsanity_lua_execute(s, sys.argv[2].encode(), b'@escape', ctypes.byref(e))
assert r == 0 and e.value and b'instruction limit' in ctypes.string_at(e)
api.packsanity_lua_close(s)
"""
        cases = [
            "while true do pcall(function() while true do end end) end",
            "while true do pcall(function() pcall(function() while true do end end) end) end",
            "while true do xpcall(function() while true do end end, function(e) return e end) end",
            "while true do xpcall(function() error('x') end, function() while true do end end) end",
            "while true do local c=coroutine.create(function() while true do end end); coroutine.resume(c) end",
            "while true do local f=coroutine.wrap(function() while true do end end); pcall(f) end",
        ]
        for mode in ('call', 'refresh'):
            for source in cases:
                with self.subTest(mode=mode, source=source):
                    try:
                        result = subprocess.run([sys.executable, '-c', child, str(self.library), source, mode], capture_output=True, text=True, timeout=2)
                    except subprocess.TimeoutExpired:
                        self.fail('native call did not return within subprocess timeout')
                    self.assertEqual(0, result.returncode, result.stderr)

    def test_protected_calls_and_coroutine_yields_keep_lua_semantics(self):
        self.assertEqual((1, ''), self.execute("""
            local ok, a, b = pcall(function(x,y) return x,y end, 4, 5)
            assert(ok and a == 4 and b == 5)
            local err; ok, err = pcall(error, 'ordinary')
            assert(not ok and err:find('ordinary'))
            ok, a = xpcall(function(x) error(x) end, function(e) return 'handled:' .. e end, 'bad')
            assert(not ok and a:find('handled:'))
            co = coroutine.create(function()
                local success, value = pcall(function() return coroutine.yield('pause') end)
                return success, value
            end)
            ok, a = coroutine.resume(co); assert(ok and a == 'pause')
        """))
        self.assertEqual((1, ''), self.execute("""
            local ok, success, value = coroutine.resume(co, 'continued')
            assert(ok and success and value == 'continued')
            local c = coroutine.create(function()
                return xpcall(function(v) return coroutine.yield(v) end, function(e) return e end, 'xpause')
            end)
            local first, yielded = coroutine.resume(c); assert(first and yielded == 'xpause')
            local resumed, success2, result2 = coroutine.resume(c, 'xcontinued')
            assert(resumed and success2 and result2 == 'xcontinued')
            assert(package.loaded._G.pcall == pcall and package.loaded.coroutine.resume == coroutine.resume)
            local f = coroutine.wrap(function() local x = coroutine.yield(12); return x end)
            assert(f() == 12 and f(13) == 13)
            local sum = 0; for i=1,20000 do sum = sum + i end
            assert(sum == 200010000)
        """))

    def test_reports_the_actual_pin_and_retains_sandbox(self):
        self.assertEqual((1, ""), self.execute("""
            assert(__packsanity_lua_release == 'Lua 5.4.9')
            assert(io == nil and debug == nil and dofile == nil and loadfile == nil)
            local allowed = {clock=true, date=true, difftime=true, time=true}
            for key in pairs(os) do assert(allowed[key]) end
            assert(package.loaded.os == nil or package.loaded.os == os)
            assert(package.loadlib == nil and package.searchpath == nil)
            assert(package.path == '' and package.cpath == '')
            assert(package.searchers[2] == nil and package.searchers[3] == nil)
        """))

    def load_host(self):
        self.api.packsanity_lua_close(self.state)
        self.state = self.api.packsanity_lua_create(16 * 1024 * 1024, 2_000_000)
        self.assertTrue(self.state)
        self.assertEqual((1, ""), self.execute(self.bootstrap))

    def test_autotracker_method_observes_connection_and_disconnect(self):
        self.load_host()
        self.assertEqual((1, ""), self.execute("""
            assert(AutoTracker:GetConnectionState('AP') == 0)
            Archipelago.__connected = true
            assert(AutoTracker:GetConnectionState('AP') == 3, 'method ignores connected AP')
            assert(AutoTracker.GetConnectionState('AP') == 3)
            assert(AutoTracker:GetConnectionState('SNES') == 0)
            Archipelago.__connected = false
            assert(AutoTracker:GetConnectionState('AP') == 0)
        """))

    def test_frame_handlers_receive_elapsed_seconds_in_the_production_bridge(self):
        self.load_host()
        self.assertEqual((1, ""), self.execute("""
            last_elapsed = -1
            ScriptHost:AddOnFrameHandler('elapsed', function(elapsed)
                assert(type(elapsed) == 'number' and elapsed >= 0)
                last_elapsed = elapsed
            end)
            PackSanityRunFrame(1.25)
            assert(last_elapsed == 1.25)
            PackSanityRunFrame()
            assert(last_elapsed == 0)
            assert(PackSanityDrainCallbackErrors() == '')
        """))

    def test_refresh_budget_accumulates_across_native_calls(self):
        begin = self.api.packsanity_lua_begin_refresh
        begin.argtypes = [ctypes.c_void_p, ctypes.c_int64]
        end = self.api.packsanity_lua_end_refresh
        end.argtypes = [ctypes.c_void_p]
        begin(self.state, 20_000)
        self.assertEqual((1, ""), self.execute("for i=1,6000 do local x=i end"))
        result, message = self.execute("for i=1,6000 do local x=i end")
        self.assertEqual(0, result)
        self.assertIn("refresh instruction limit", message)
        end(self.state)
        self.assertEqual((1, ""), self.execute("assert(true)"))

    def test_refresh_exhaustion_cannot_be_caught_by_pack(self):
        begin = self.api.packsanity_lua_begin_refresh
        begin.argtypes = [ctypes.c_void_p, ctypes.c_int64]
        begin(self.state, 10_000)
        result, message = self.execute("pcall(function() for i=1,10000 do local x=i end end)")
        self.assertEqual(0, result)
        self.assertIn("refresh instruction limit", message)
        result, _ = self.execute("after_failure = true")
        self.assertEqual(0, result)

    def test_caught_per_call_limit_latches_refresh_protection(self):
        begin = self.api.packsanity_lua_begin_refresh
        begin.argtypes = [ctypes.c_void_p, ctypes.c_int64]
        end = self.api.packsanity_lua_end_refresh
        end.argtypes = [ctypes.c_void_p]
        # Aggregate budget is ample: only the existing per-call limit is reached.
        begin(self.state, 10_000_000)
        result, message = self.execute("local ok = pcall(function() while true do end end); caught_limit = not ok")
        self.assertEqual(0, result, 'Caught per-call exhaustion must not report successful refresh')
        self.assertIn('refresh instruction limit', message)
        self.assertEqual(0, self.execute('after_failure = true')[0])
        end(self.state)
        self.assertEqual((1, ''), self.execute('assert(after_failure == nil)'))

    def test_instruction_and_memory_failures_recover_in_the_same_session(self):
        result, message = self.execute("while true do end")
        self.assertEqual(0, result)
        self.assertIn("instruction limit", message)
        self.assertEqual((1, ""), self.execute("assert(2+2 == 4)"))
        result, message = self.execute("local value = string.rep('x', 32 * 1024 * 1024)")
        self.assertEqual(0, result)
        self.assertTrue(message)
        self.assertEqual((1, ""), self.execute("assert(string.upper('recover') == 'RECOVER')"))

    def test_production_host_hints_and_clear_do_not_corrupt_the_native_session(self):
        self.load_host()
        self.assertEqual((1, ""), self.execute("""
            assert(not Archipelago:HintItem('offline'))
            Archipelago.__connected = true
            assert(Archipelago:HintItem('A' .. string.char(0,30,31)))
            assert(Archipelago:HintLocation('B'))
            local commands = PackSanityDrainArchipelagoCommands()
            assert(commands == 'hint_item' .. string.char(30) .. '41001e1f' .. string.char(31) .. 'hint_location' .. string.char(30) .. '42')
            Archipelago:HintItem('discard')
            PackSanityDiscardHintCommands()
            assert(PackSanityDrainArchipelagoCommands() == '')
            package.preload['scripts/root_probe'] = function()
                root_probe_count = (root_probe_count or 0) + 1
                return true
            end
            assert(ScriptHost:LoadScript('/scripts/root_probe.lua'))
            assert(ScriptHost:LoadScript('./scripts/root_probe.lua'))
            assert(root_probe_count == 2)
            assert(ScriptHost:LoadScript('/SCRIPTS/ROOT_PROBE.lua'))
            assert(root_probe_count == 3)
            assert(not ScriptHost:LoadScript('/etc/passwd'))
            assert(not ScriptHost:LoadScript('../scripts/root_probe.lua'))
            PackSanityDefine('items.json', '[{"type":"toggle","codes":"switch"}]', {}, {})
            assert(Tracker:AddItems('items.json'))
            local item = assert(Tracker:FindObjectForCode('switch'))
            item.Active = 1
            assert(item.Active and Tracker:ProviderCountForCode('switch') == 1)
            item.Active = 0
            assert(not item.Active and Tracker:ProviderCountForCode('switch') == 0)
            item.Active = -1
            assert(not item.Active)
            item.Active = 0.0
            assert(item.Active)
        """))

    def test_sessions_remain_isolated_across_close_and_recreation(self):
        self.assertEqual((1, ""), self.execute("session_value = 'original'"))
        original = self.state
        other = self.api.packsanity_lua_create(16 * 1024 * 1024, 100_000)
        self.assertTrue(other)
        try:
            self.state = other
            self.assertEqual((1, ""), self.execute("assert(session_value == nil); session_value = 'other'"))
        finally:
            self.api.packsanity_lua_close(other)
            self.state = original
        self.assertEqual((1, ""), self.execute("assert(session_value == 'original')"))
        fresh = self.api.packsanity_lua_create(16 * 1024 * 1024, 100_000)
        self.assertTrue(fresh)
        try:
            self.state = fresh
            self.assertEqual((1, ""), self.execute("assert(session_value == nil); assert(__packsanity_lua_release == 'Lua 5.4.9')"))
        finally:
            self.api.packsanity_lua_close(fresh)
            self.state = original

    def test_registered_modules_remain_text_only(self):
        error = ctypes.c_void_p()
        self.assertEqual(0, self.api.packsanity_lua_register_module(self.state, b"binary", b"\x1bLua", b"@binary", ctypes.byref(error)))
        self.assertTrue(error.value)
        self.api.packsanity_lua_free_string(error)
        self.assertEqual((1, ""), self.execute("local m = setmetatable({}, {__mode='kv'}); collectgarbage(); assert(type(m) == 'table')"))


if __name__ == "__main__":
    unittest.main()

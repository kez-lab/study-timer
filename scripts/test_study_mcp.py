"""CLI routing checks with no ADB or emulator dependency."""
import io
import json
import sys
import unittest
from contextlib import redirect_stderr, redirect_stdout
from unittest.mock import patch

import study_mcp as cli


class StudyTargetsTest(unittest.TestCase):
    def setUp(self):
        self.devices = {"emulator-5554": "device", "emulator-5556": "device"}
        inventory = patch.object(cli, "devices", return_value=self.devices)
        inventory.start()
        self.addCleanup(inventory.stop)

    @patch.object(cli, "Client")
    @patch.object(cli, "on_device")
    def test_refuse_ambiguous_or_broadcast_commands_before_connecting(self, on_device, client):
        for args in [
            ["api_clear_mocks"], ["--all", "study_fixture"], ["--all", "demo"],
            ["--device", "emulator-5554", "--device", "emulator-5556"],
            ["--port", "18787", "--port", "28787"], ["--device", "unknown"],
        ]:
            with self.subTest(args=args), patch.object(sys, "argv", ["cli", *args]), \
                    redirect_stderr(io.StringIO()), self.assertRaises(SystemExit) as error:
                cli.main()
            self.assertEqual(error.exception.code, 2)
        client.assert_not_called()
        on_device.assert_not_called()

    @patch.object(cli, "on_device")
    def test_overview_reports_unreachable_and_offline_peers(self, on_device):
        self.devices.update({"emulator-5558": "offline", "usb": "device"})
        peer = on_device.return_value.__enter__.return_value
        peer.instance = "first"
        peer.call.return_value = {"points": 5}
        on_device.side_effect = [on_device.return_value, OSError("unavailable")]
        with redirect_stdout(io.StringIO()) as output:
            self.assertEqual(cli.overview(), 1)
        self.assertEqual(json.loads(output.getvalue()), {
            "emulator-5554": {"instanceId": "first", "status": {"points": 5}},
            "emulator-5556": {"error": "unavailable"},
            "emulator-5558": {"error": "offline"},
        })
        peer.call.assert_called_once_with("study_status")

    @patch.object(cli, "run")
    @patch.object(cli, "Client")
    def test_existing_single_device_and_explicit_port_still_work(self, client, _run):
        with patch.object(sys, "argv", ["cli", "--port", "28787"]):
            cli.main()
        client.assert_called_once_with(28787)
        del self.devices["emulator-5556"]
        with patch.object(sys, "argv", ["cli"]):
            cli.main()
        client.assert_called_with(18787)


if __name__ == "__main__":
    unittest.main()

import http.client
import io
import unittest
import time
import wave
from smoke_fixture import (
    AudioFixture, STATION_ID, STATION_NAME, backup, fixture_metadata_selected, range_bounds, tone_wav,
    INVALID_PLAYLIST_NAME, VALID_PLAYLIST_NAME, PARTIAL_NAME, FIRST_NAME, SECOND_NAME, DUPLICATE_NAME,
    FIRST_URL, SECOND_URL, playlist_fixtures, assert_playlist_snapshot,
)


class AudioFixtureTest(unittest.TestCase):
    def test_tone_is_nonzero_pcm_wav(self):
        with wave.open(io.BytesIO(tone_wav(1, 8000))) as reader:
            self.assertEqual((reader.getnchannels(), reader.getsampwidth(), reader.getframerate(),
                              reader.getnframes()), (1, 2, 8000, 8000))
            self.assertTrue(any(reader.readframes(8000)))

    def test_ordinary_backup_has_stable_station_id(self):
        data = backup(43210)
        self.assertEqual(data["format"], "mradio-backup")
        self.assertEqual(data["schema"], 1)
        self.assertEqual(data["favorites"], [STATION_ID])
        self.assertEqual(data["stations"][0]["id"], STATION_ID)
        self.assertEqual(data["stations"][0]["name"], STATION_NAME)
        self.assertEqual(data["stations"][0]["streams"], ["http://10.0.2.2:43210/tone.wav"])

    def test_playlist_fixtures_include_late_failure_and_nonalphabetical_duplicate_batch(self):
        fixtures = playlist_fixtures()
        bad = fixtures[INVALID_PLAYLIST_NAME].splitlines()
        self.assertEqual(bad[0], "#EXTM3U")
        self.assertIn(PARTIAL_NAME, bad[1])
        self.assertTrue(bad[2].startswith("https://radio.example.invalid/"))
        self.assertTrue(bad[-1].startswith("file:///"))
        good = fixtures[VALID_PLAYLIST_NAME].splitlines()
        self.assertEqual(good.count(FIRST_URL), 2)
        self.assertEqual(good.count(SECOND_URL), 1)
        self.assertIn(FIRST_NAME, good[1])
        self.assertIn(DUPLICATE_NAME, good[3])
        self.assertIn(SECOND_NAME, good[5])
        self.assertGreater(FIRST_NAME, SECOND_NAME)  # exact insertion order, not alphabetically sorted

    def test_backup_snapshot_checks_atomicity_ids_duplicates_and_order(self):
        import copy
        data = backup(43210)
        self.assertEqual(assert_playlist_snapshot(data, 43210, False)["favorites"], [STATION_ID])
        added = [{"id": "custom:ci-first", "name": FIRST_NAME, "streams": [FIRST_URL]},
                 {"id": "custom:ci-second", "name": SECOND_NAME, "streams": [SECOND_URL]}]
        data["stations"].extend(added)
        data["favorites"].extend(s["id"] for s in added)
        self.assertEqual(assert_playlist_snapshot(data, 43210, True)["favorites"],
                         [STATION_ID, "custom:ci-first", "custom:ci-second"])
        with self.assertRaises(AssertionError):
            assert_playlist_snapshot(data, 43210, False)
        wrong = copy.deepcopy(data)
        wrong["stations"][1], wrong["stations"][2] = wrong["stations"][2], wrong["stations"][1]
        with self.assertRaises(AssertionError):
            assert_playlist_snapshot(wrong, 43210, True)
        wrong = copy.deepcopy(data)
        wrong["favorites"].pop()
        with self.assertRaises(AssertionError):
            assert_playlist_snapshot(wrong, 43210, True)
        wrong = copy.deepcopy(data)
        wrong["stations"][2]["id"] = wrong["stations"][1]["id"]
        with self.assertRaises(AssertionError):
            assert_playlist_snapshot(wrong, 43210, True)
        wrong = copy.deepcopy(data)
        wrong["stations"].append({"id": "custom:partial", "name": PARTIAL_NAME,
                                  "streams": ["https://radio.example.invalid/partial"]})
        with self.assertRaises(AssertionError):
            assert_playlist_snapshot(wrong, 43210, True)

    def test_metadata_must_name_current_station(self):
        self.assertTrue(fixture_metadata_selected("metadata: size=5, description=CI test tone"))
        self.assertFalse(fixture_metadata_selected("queue: CI test tone\nmetadata: description=Radio alarm"))
        self.assertFalse(fixture_metadata_selected("metadata: null"))

    def test_range_bounds(self):
        self.assertEqual(range_bounds(None, 10), (0, 9))
        self.assertEqual(range_bounds("bytes=2-", 10), (2, 9))
        self.assertEqual(range_bounds("bytes=2-99", 10), (2, 9))
        self.assertEqual(range_bounds("bytes=2-4", 10), (2, 4))
        self.assertIsNone(range_bounds("bytes=10-", 10))
        self.assertIsNone(range_bounds("bytes=7-2", 10))
        self.assertIsNone(range_bounds("bytes=-3", 10))

    def test_http_range_and_offline_recovery(self):
        data = b"abcdefghij"
        with AudioFixture(data) as fixture:
            def request(method="GET", headers=None):
                client = http.client.HTTPConnection("127.0.0.1", fixture.port, timeout=5)
                try:
                    client.request(method, "/tone.wav", headers=headers or {})
                    response = client.getresponse()
                    return response.status, response.read(), response.getheader("Content-Range")
                finally:
                    client.close()

            def assert_count(expected):
                for _ in range(20):
                    if fixture.requests() >= expected:
                        break
                    time.sleep(.025)
                self.assertEqual(fixture.requests(), expected)

            self.assertEqual(request("HEAD"), (200, b"", None))
            assert_count(0)
            self.assertEqual(request(), (200, data, None))
            self.assertEqual(request(headers={"Range": "bytes=2-4"}), (206, b"cde", "bytes 2-4/10"))
            assert_count(2)
            self.assertEqual(request(headers={"Range": "bytes=11-"}), (416, b"", "bytes */10"))
            fixture.set_available(False)
            self.assertEqual(request()[0], 503)
            assert_count(2)
            fixture.set_available(True)
            self.assertEqual(request()[0], 200)
            assert_count(3)


if __name__ == "__main__":
    unittest.main()

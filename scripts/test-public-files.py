#!/usr/bin/env python3
"""Synthetic regression tests for the publication guard; contains no real credentials."""
import importlib.util
import json
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location('public_guard', Path(__file__).with_name('check-public-files.py'))
guard = importlib.util.module_from_spec(spec)
spec.loader.exec_module(guard)


class PublicGuardTest(unittest.TestCase):
    def test_generated_and_private_files_rejected(self):
        for path in ['dist/app.apk', 'private/plan.json', 'gym_training_plan.json', 'photos/machine.jpg', 'app/local.properties', 'records.db', '.env.local']:
            self.assertTrue(guard.inspect(path, b'{}'), path)

    def test_public_example_is_allowed(self):
        self.assertEqual([], guard.inspect('app/src/main/assets/starter_plan.json', b'{"workouts": []}'))
        self.assertEqual([], guard.inspect('README.md', b'Contact sample@example.invalid for this synthetic example.'))

    def test_credentials_and_email_are_detected(self):
        fake = ('ghp_' + 'A' * 36).encode()
        self.assertTrue(any('token' in rule for rule in guard.inspect('config.txt', fake)))
        address = ('a_person' + '@' + 'mail.invalid').encode()
        self.assertTrue(any('email' in rule for rule in guard.inspect('notes.txt', address)))
        path = ('/' + 'Users' + '/sample_account/work').encode()
        self.assertTrue(any('home directory' in rule for rule in guard.inspect('notes.txt', path)))

    def test_plan_profiles_rejected(self):
        data = json.dumps({'workouts': [], 'trainees': {'person': 'synthetic'}}).encode()
        self.assertTrue(any('metadata' in rule for rule in guard.inspect('example.json', data)))

    def test_only_verified_wrapper_binary_is_allowed(self):
        self.assertTrue(guard.inspect(guard.WRAPPER, b'changed binary'))
        root = Path(__file__).resolve().parent.parent
        self.assertEqual([], guard.inspect(guard.WRAPPER, (root / guard.WRAPPER).read_bytes()))
        self.assertTrue(guard.inspect('unknown.bin', b'\x00\xff'))

    def test_environment_examples_still_receive_content_checks(self):
        self.assertEqual([], guard.inspect('.env.example', b'EXAMPLE=placeholder'))
        self.assertTrue(guard.inspect('.env.example', ('ghp_' + 'Z' * 36).encode()))


if __name__ == '__main__':
    unittest.main()

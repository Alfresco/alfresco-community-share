import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


class MavenReleaseTests(unittest.TestCase):
    def run_release(self, version, evaluate_exit_code=0):
        with tempfile.TemporaryDirectory() as directory:
            temporary = Path(directory)
            commands = temporary / "commands.jsonl"
            git = temporary / "git"
            git.write_text("#!/bin/sh\nexit 0\n")
            git.chmod(0o755)
            mvn = temporary / "mvn"
            mvn.write_text(
                f"#!{sys.executable}\n"
                "import json, os, sys\n"
                "with open(os.environ['COMMAND_LOG'], 'a') as log:\n"
                "    log.write(json.dumps(sys.argv[1:]) + '\\n')\n"
                "if 'help:evaluate' in sys.argv:\n"
                "    print(os.environ['POM_VERSION'])\n"
                "    sys.exit(int(os.environ['EVALUATE_EXIT_CODE']))\n"
            )
            mvn.chmod(0o755)
            result = subprocess.run(
                ["bash", str(Path(__file__).with_name("maven_release.sh"))],
                env={
                    **os.environ,
                    "PATH": f"{temporary}{os.pathsep}{os.environ['PATH']}",
                    "COMMAND_LOG": str(commands),
                    "POM_VERSION": version,
                    "EVALUATE_EXIT_CODE": str(evaluate_exit_code),
                    "BRANCH_NAME": "release/25.3",
                    "GIT_EMAIL": "test@example.invalid",
                    "GIT_USERNAME": "test",
                    "GIT_PASSWORD": "test",
                    "GITHUB_RUN_NUMBER": "123",
                },
                capture_output=True,
                text=True,
            )
            return result, [json.loads(line) for line in commands.read_text().splitlines()]

    def test_release_profiles(self):
        for version, profiles in (
            ("25.3.12.2-SNAPSHOT", "ags"),
            ("25.3.13-M.1-SNAPSHOT", "ags"),
            ("25.3.13-A.1-SNAPSHOT", "ags,prerelease"),
        ):
            with self.subTest(version=version):
                result, commands = self.run_release(version)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertEqual(len(commands), 2)
                self.assertIn(f"-P{profiles}", commands[1])
                self.assertIn(
                    f"-Darguments=-Dmaven.javadoc.skip=true -P{profiles} "
                    "-DskipTests -Dbuild-number=123",
                    commands[1],
                )
                self.assertIn("release:perform", commands[1])

    def test_version_evaluation_failure_prevents_release(self):
        result, commands = self.run_release("", evaluate_exit_code=7)
        self.assertEqual(result.returncode, 7)
        self.assertEqual(len(commands), 1)
        self.assertIn("help:evaluate", commands[0])


if __name__ == "__main__":
    unittest.main()

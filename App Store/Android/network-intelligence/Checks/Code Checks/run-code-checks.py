from pathlib import Path
import shutil
import subprocess
import tempfile


PROJECT_ROOT = Path(__file__).resolve().parents[2]
APPLICATION_ROOT = PROJECT_ROOT / "Android App"

SOURCE_FILES = [
    "backgroundtasks/CancellationToken.java",
    "devicediscovery/Ipv4ScanScope.java",
    "devicediscovery/DiscoveredDevice.java",
    "devicediscovery/DeviceScanner.java",
    "internetdiagnostics/ResponseReader.java",
    "networkconnection/NetworkChangedException.java",
    "networkconnection/NetworkConnection.java",
    "networkconnection/WifiDetailsFormatter.java",
]


def main():
    compiler = [shutil.which("javac")] if shutil.which("javac") else [
        "java", "com.sun.tools.javac.Main"
    ]
    package_root = APPLICATION_ROOT / "Code (Java Classes)/com/networkintelligence/app"
    sources = [str(package_root / name) for name in SOURCE_FILES]
    sources.append(str(Path(__file__).with_name("LogicRegressionChecks.java")))

    with tempfile.TemporaryDirectory(prefix="network-intelligence-checks-") as output:
        subprocess.run(
            compiler + ["--release", "17", "-encoding", "UTF-8", "-d", output] + sources,
            check=True,
            timeout=60,
        )
        subprocess.run(
            ["java", "-cp", output, "com.networkintelligence.checks.LogicRegressionChecks"],
            check=True,
            timeout=30,
        )


if __name__ == "__main__":
    main()

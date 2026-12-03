from pathlib import Path
import re
import xml.etree.ElementTree as ElementTree


PROJECT_ROOT = Path(__file__).resolve().parents[2]
APPLICATION_ROOT = PROJECT_ROOT / "Android App"
ANDROID_NAMESPACE = "{http://schemas.android.com/apk/res/android}"


def require(condition, message):
    if not condition:
        raise AssertionError(message)


def main():
    require(not any(path.is_file() for path in PROJECT_ROOT.iterdir()), "Loose file at project root.")
    require(not any(path.is_file() for path in APPLICATION_ROOT.iterdir()), "Loose file at Android App root.")

    expected_folders = {
        "Android App", "Build Configuration", "Checks", "Documentation"
    }
    require(
        {path.name for path in PROJECT_ROOT.iterdir()} == expected_folders,
        "Unexpected or missing project folder.",
    )

    classes = {}
    java_root = APPLICATION_ROOT / "Code (Java Classes)"
    package_root = java_root / "com/networkintelligence/app"
    require(not any(path.is_file() for path in package_root.iterdir()), "Loose file at application package root.")
    java_files = sorted(java_root.rglob("*.java"))

    for path in java_files:
        content = path.read_text(encoding="utf-8")
        package = re.search(r"^package ([a-zA-Z0-9_.]+);", content, re.MULTILINE)
        public_type = re.search(r"public\s+(?:final\s+)?(?:class|interface|enum)\s+(\w+)", content)
        require(package is not None and public_type is not None, f"Missing package or public type: {path}")
        require(public_type.group(1) == path.stem, f"Filename/type mismatch: {path}")
        qualified_name = package.group(1) + "." + path.stem
        require(
            path.relative_to(java_root) == Path(package.group(1).replace(".", "/")) / path.name,
            f"Package/source path mismatch: {path}",
        )
        require(qualified_name not in classes, f"Duplicate Java type: {qualified_name}")
        require(not re.search(r"^import .*\.\*;", content, re.MULTILINE), f"Wildcard import: {path}")
        require("\t" not in content, f"Mixed indentation: {path}")
        classes[qualified_name] = path

    for path in java_files:
        for imported in re.findall(
            r"^import (com\.networkintelligence\.[a-zA-Z0-9_.]+);",
            path.read_text(encoding="utf-8"),
            re.MULTILINE,
        ):
            require(
                imported in classes or imported == "com.networkintelligence.app.R",
                f"Unresolved project import {imported} in {path}",
            )

    for path in (APPLICATION_ROOT / "Resources").rglob("*.xml"):
        ElementTree.parse(path)

    module_folder = PROJECT_ROOT / "Build Configuration" / "Android App"
    module_text = (module_folder / "build.gradle").read_text(encoding="utf-8")

    for source_path in re.findall(r"'([^']*\.\./[^']*)'", module_text):
        require((module_folder / source_path).exists(), f"Missing configured source path: {source_path}")

    manifest_path = APPLICATION_ROOT / "Application Setup" / "AndroidManifest.xml"
    application = ElementTree.parse(manifest_path).getroot().find("application")
    require(application is not None, "Application missing from manifest.")
    require(application.get(ANDROID_NAMESPACE + "usesCleartextTraffic") == "false", "Cleartext traffic enabled.")

    for activity in application.findall("activity"):
        name = activity.get(ANDROID_NAMESPACE + "name")
        qualified_name = "com.networkintelligence.app" + name if name.startswith(".") else name
        require(qualified_name in classes, f"Missing manifest activity: {qualified_name}")

    required_files = [
        "Build Configuration/settings.gradle",
        "Build Configuration/build.gradle",
        "Build Configuration/Android App/build.gradle",
        "Build Configuration/gradlew",
        "Build Configuration/gradlew.bat",
        "Build Configuration/gradle/wrapper/gradle-wrapper.jar",
        "Build Configuration/gradle/wrapper/gradle-wrapper.properties",
        "Checks/Code Checks/run-code-checks.py",
        "Checks/Code Checks/LogicRegressionChecks.java",
        "Documentation/README.md",
    ]

    for name in required_files:
        require((PROJECT_ROOT / name).is_file(), f"Missing project file: {name}")

    repository_root = PROJECT_ROOT.parents[2]
    require(
        (repository_root / ".github/workflows/network-intelligence.yml").is_file(),
        "Missing app-store build workflow.",
    )

    wrapper = (PROJECT_ROOT / "Build Configuration/gradle/wrapper/gradle-wrapper.properties").read_text()
    require("gradle-8.9-bin.zip" in wrapper, "Unexpected Gradle version.")
    require(re.search(r"^distributionSha256Sum=[a-f0-9]{64}$", wrapper, re.MULTILINE), "Missing wrapper checksum.")

    print(f"Project checks passed: {len(java_files)} application Java files, no loose root files.")


if __name__ == "__main__":
    main()

"""Fix: the engine returned null for Crazy Clone's own app info when virtual user 0 did not exist,
which crashed ActivityThread.handleBindApplication."""
import sys

path = sys.argv[1] + "/Bcore/src/main/java/top/niunaijun/blackbox/fake/service/IPackageManagerProxy.java"
source = open(path, encoding="utf-8").read()
start = source.index("class GetApplicationInfo extends MethodHook")
line = "String packageName = (String) args[0];"
at = source.index(line, start) + len(line)
fix = """
            if (BlackBoxCore.getHostPkg().equals(packageName)) {
                return method.invoke(who, args);
            }"""
open(path, "w", encoding="utf-8").write(source[:at] + fix + source[at:])

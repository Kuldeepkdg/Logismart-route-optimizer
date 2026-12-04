#!/usr/bin/env bash
# Build without Maven: compile, run JUnit tests, package an executable jar.
# Needs JDK 17+, and junit-4.13.2.jar + hamcrest-core-1.3.jar in lib/ for the tests.
set -e
rm -rf build && mkdir -p build/classes build/test-classes
javac --release 17 -d build/classes $(find src/main/java -name "*.java")
if ls lib/junit-*.jar >/dev/null 2>&1; then
  CP="build/classes:$(ls lib/*.jar | tr '\n' ':')"
  javac --release 17 -cp "$CP" -d build/test-classes $(find src/test/java -name "*.java")
  java -cp "build/test-classes:$CP" org.junit.runner.JUnitCore \
    com.logismart.optimizer.FunctionalTest com.logismart.optimizer.AlgorithmValidationTest
fi
jar --create --file build/logismart-optimizer.jar --main-class com.logismart.optimizer.App -C build/classes .
echo "Built build/logismart-optimizer.jar"

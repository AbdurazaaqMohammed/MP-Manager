# MP-Manager

Android Java project (Gradle). Keep commits local; never push.

Compile and run unit tests with Gradle:

```
./gradlew :app:compileFullDebugJavaWithJavac
./gradlew :app:testFullDebugUnitTest
./gradlew :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.rules.Ste100ProseGateTest'
```

Archived standards for human reference live in `docs/archive/`.

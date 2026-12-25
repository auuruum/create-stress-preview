# PROTOTYPE: universal forecast

Throwaway code. It answers one question: can we forecast any kinetic block without a list of known blocks?

It forecasts a placement on a headless test server, really places the block, then compares the forecast with what Create did.

Run with JDK 21 as `JAVA_HOME`:

    ./gradlew runGameTestServer

The report is written to `run/report.txt`. The last clean run is saved in [RESULT.txt](RESULT.txt).

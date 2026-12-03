# Archive dependency selection for Explorash 0.3.0-beta

**Checked 2026-12-02.** The app uses ZIP4J `2.11.6` (`net.lingala.zip4j:zip4j`) and Junrar `8.1.2` (`com.github.junrar:junrar`) from Maven Central. Maven Central metadata lists both versions; ZIP4J's official README also shows 2.11.6 as its Gradle/Maven example. [1] [2] [3]

ZIP4J supports Android and exposes `ZipFile.getFileHeaders()` and `ZipFile.getInputStream(FileHeader)`. Explorash lists entries and streams them through its own path validation rather than asking the library to extract untrusted paths directly. [4] [5]

Junrar supports reading/extracting RAR files and exposes `Archive.getFileHeaders()`, `Archive.getInputStream(FileHeader)`, `FileHeader.getFileName()`, and `FileHeader.isDirectory()`. Explorash uses entry streams and independently validates each destination path. Junrar is used only for RAR reading/extraction; its project states code may not be used to recreate the RAR compression algorithm. [6] [7]

## References

[1]: https://repo.maven.apache.org/maven2/net/lingala/zip4j/zip4j/maven-metadata.xml "Maven Central ZIP4J version metadata"
[2]: https://repo.maven.apache.org/maven2/com/github/junrar/junrar/maven-metadata.xml "Maven Central Junrar version metadata"
[3]: https://github.com/srikanth-lingala/zip4j "ZIP4J official repository and README"
[4]: https://javadoc.io/static/net.lingala.zip4j/zip4j/2.11.6/net/lingala/zip4j/ZipFile.html "ZIP4J 2.11.6 ZipFile API"
[5]: https://github.com/srikanth-lingala/zip4j "ZIP4J Android support and entry-stream examples"
[6]: https://github.com/junrar/junrar "Junrar official README, capabilities, and license notice"
[7]: https://raw.githubusercontent.com/junrar/junrar/master/src/main/java/com/github/junrar/Archive.java "Junrar Archive entry-list and stream APIs"

package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The code samples of README.md, verbatim. Keep both in sync.
 */
class ReadmeExamplesTest {

    private static final String POM =
            "<project>\n" +
            "    <dependencies>\n" +
            "        <dependency>\n" +
            "            <groupId>junit</groupId>\n" +
            "            <artifactId>junit</artifactId>\n" +
            "            <version>3.8.1</version>\n" +
            "            <scope>test</scope>\n" +
            "        </dependency>\n" +
            "        <dependency>\n" +
            "            <groupId>org.slf4j</groupId>\n" +
            "            <artifactId>slf4j-api</artifactId>\n" +
            "        </dependency>\n" +
            "    </dependencies>\n" +
            "</project>\n";

    @TempDir
    Path tempDir;

    private Path pomFile() throws IOException {
        Path file = tempDir.resolve("pom.xml");
        Files.write(file, POM.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    // ------------------------------------------------------------------ Edit

    @Test
    void edit() throws IOException {
        Path pomFile = pomFile();

        // README: begin edit
        VDocument doc = VDocument.parse(pomFile)
            .root()
                .get("dependencies")
                    .add("dependency")
                        .add("groupId").text("com.github.djeang").__
                        .add("artifactId").text("vincer-dom").__
                        .add("version").text("2.0.0").__.__
                    .apply(this::removeTestDependencies).__
                .get("distributionManagement")          // absent: returns a placeholder
                    .get("repository")
                        .get("id").make().text("my-repo").__   // make() creates it and its missing parents
                        .get("url").make().text("https://repo.example.com").__.__.__.__;
        doc.save();
        // README: end edit

        VDocument saved = VDocument.parse(pomFile);
        List<VElement<Void>> deps = saved.root().get("dependencies").children("dependency");
        assertEquals(2, deps.size());
        assertEquals("slf4j-api", deps.get(0).get("artifactId").text());
        assertEquals("vincer-dom", deps.get(1).get("artifactId").text());
        assertEquals("my-repo", saved.root().get("distributionManagement/repository/id").text());
        assertEquals("https://repo.example.com", saved.root().get("distributionManagement/repository/url").text());
    }

    // README: begin removeTestDependencies
    private void removeTestDependencies(VElement<?> dependencies) {
        dependencies.children("dependency").stream()
                .filter(dependency -> "test".equals(dependency.get("scope").text()))
                .forEach(VElement::remove);
    }
    // README: end removeTestDependencies

    // ------------------------------------------------------------------ Read

    @Test
    void read() throws IOException {
        Path pomFile = pomFile();
        List<String> lines = new ArrayList<>();

        // README: begin read
        VDocument doc = VDocument.parse(pomFile);
        for (VElement<Void> dep : doc.root().get("dependencies").children("dependency")) {
            lines.add(dep.get("groupId").text() + ":" + dep.get("artifactId").text() + ":" + dep.get("version").text());
        }
        // README: end read

        assertEquals(2, lines.size());
        assertEquals("junit:junit:3.8.1", lines.get(0));
        assertEquals("org.slf4j:slf4j-api:null", lines.get(1));

        // README: begin read-missing
        String url = doc.root().get("distributionManagement/repository/url").text();    // null, no exception
        VElement<Void> junit = doc.root().get("dependencies").child("dependency",
                dep -> "junit".equals(dep.get("artifactId").text()));                  // null if none matches
        // README: end read-missing

        assertNull(url);
        assertEquals("3.8.1", junit.get("version").text());
        assertFalse(doc.root().get("distributionManagement").exists());
    }

    // ------------------------------------------------------------------ Create

    @Test
    void create() {
        // README: begin create
        String xml = VDocument.of("accounts")
            .root()
                .add("account").attr("id", "1")
                    .add("owner").text("Jane Doe").__.__
                .add("account").attr("id", "2").__.__
            .printAsString();
        // README: end create

        String expected =
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n" +
                "<accounts>\n" +
                "    <account id=\"1\">\n" +
                "        <owner>Jane Doe</owner>\n" +
                "    </account>\n" +
                "    <account id=\"2\"/>\n" +
                "</accounts>\n";
        assertEquals(expected, normalize(xml));
    }

    // ------------------------------------------------------------------ XPath

    @Test
    void xPath() throws IOException {
        VDocument doc = VDocument.parse(pomFile());

        // README: begin xpath
        List<VElement<Void>> testDeps = doc.xPath("/project/dependencies/dependency[scope='%s']", "test");
        String artifactId = testDeps.get(0).get("artifactId").text();    // "junit"
        // README: end xpath

        assertEquals(1, testDeps.size());
        assertEquals("junit", artifactId);
    }

    // ------------------------------------------------------------------ Namespaces

    @Test
    void namespaces() throws IOException {
        Path pomFile = tempDir.resolve("pom.xml");
        Files.write(pomFile, POM.replace("<project>", "<project xmlns=\"http://maven.apache.org/POM/4.0.0\">")
                .getBytes(StandardCharsets.UTF_8));

        // README: begin namespaces
        VDocument doc = VDocument.parse(pomFile, VDocument.secureDocumentBuilder(true))
                .bindNamespace("pom", "http://maven.apache.org/POM/4.0.0");
        List<VElement<Void>> deps = doc.xPath("/pom:project/pom:dependencies/pom:dependency");
        doc.root().get("dependencies").add("dependency");    // created in the POM namespace
        // README: end namespaces

        assertEquals(2, deps.size());
        assertEquals(3, doc.xPath("//pom:dependency").size());
        assertEquals("http://maven.apache.org/POM/4.0.0", doc.root().get("dependencies").namespaceUri());
    }

    // Line separators and the newline the JDK transformer may omit after the declaration vary between JDKs.
    private static String normalize(String xml) {
        return xml.replace("\r\n", "\n").replace("?><", "?>\n<");
    }
}

package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Test;

import javax.xml.xpath.XPathExpression;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;


public class EditTest {

    @Test
    void editMavenPom() {
        InputStream is = EditTest.class.getResourceAsStream("sample-pom.xml");
        VDocument doc = VDocument.parse(is);
        int dependencyCount = doc.root().children("dependencies/dependency").size();
        int testDependencyCount = doc.xPath("/project/dependencies/dependency[scope='test']").size();
        assertTrue(testDependencyCount > 0, "the sample must have test dependencies");

        VDocument edited = doc
            .root()
                .get("dependencies")
                    .add("dependency")
                        .add("groupId").text("com.github.djeang").__
                        .add("artifactId").text("vincer-dom").__
                        .add("version").text("0.1-SNAPSHOT").__.__
                    .add("dependency")
                        .add("groupId").text("org.junit.jupiter").__
                        .add("artifactId").text("junit-jupiter-engine").__
                        .add("version").text("5.4.0").__
                        .add("scope").text("test").__.__
                    .apply(this::removeTests).__
                .get("distributionManagement")
                    .get("repository")
                        .get("id").make().text("My repo id").__
                        .get("name").make().text("My repo name").__
                        .get("url").make().text("http://myserver::8081").__.__.__.__;
        assertSame(doc, edited);

        List<VElement<Void>> dependencies = doc.root().children("dependencies/dependency");
        assertEquals(dependencyCount + 2 - testDependencyCount - 1, dependencies.size(),
                "2 added, the test ones removed, including the added junit-jupiter-engine");
        assertTrue(doc.xPath("/project/dependencies/dependency[scope='test']").isEmpty());
        assertEquals("vincer-dom", dependencies.get(dependencies.size() - 1).get("artifactId").text());
        assertEquals("My repo id", doc.root().get("distributionManagement/repository/id").text());
        assertEquals("My repo name", doc.root().get("distributionManagement/repository/name").text());
        assertEquals("http://myserver::8081", doc.root().get("distributionManagement/repository/url").text());
    }

    @Test
    void children() {
        InputStream is = EditTest.class.getResourceAsStream("sample-pom.xml");
        VDocument doc = VDocument.parse(is);
        List<VElement<Void>> dependencyEls = doc.root().get("dependencies").children("dependency");
        assertTrue(dependencyEls.size() > 3);
        VElement<Void> secondArtifactEl = dependencyEls.get(1).child("artifactId");
        assertEquals("hibernate-core", secondArtifactEl.text());
    }

    @Test
    void xPath() {
        InputStream is = EditTest.class.getResourceAsStream("sample-pom.xml");
        VDocument doc = VDocument.parse(is);
        XPathExpression xPathExpression = VXPath.compile("/project/dependencies/dependency/artifactId");
        List<VElement<Void>> dependencyEls = doc.xPath(xPathExpression);
        assertTrue(dependencyEls.size() > 3);
        assertEquals("hibernate-core", dependencyEls.get(1).text());
    }



    private void removeTests(VElement<?> dependencies) {
        dependencies.children("dependency").stream()
            .filter(dependency -> "test".equals(dependency.get("scope").text()))
            .forEach(VElement::remove);
    }
}

package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

class VElementTest {

    static VDocument pomSample() {
        return VDocument.parse(VElementTest.class.getResourceAsStream("sample-pom.xml"));
    }

    @Test
    void testRemove_firstLevel_removed() {
        VDocument sample1 = pomSample();
        assertTrue(sample1.root().get("version").exists());
        sample1.root().get("version").remove();
        assertFalse(sample1.root().get("version").exists());
        assertTrue(sample1.root().get("groupId").exists(), "siblings are kept");
    }

    @Test
    void testRemove_nestedLevel_removed() {
        VDocument sample1 = pomSample();
        VElement plugins = sample1.root().get("build").get("plugins");
        VElement firstPlugin =  plugins.get("plugin");
        int childCount = plugins.children().size();
        firstPlugin.remove();
        Assertions.assertEquals(childCount -1, plugins.children().size());

    }

    @Test
    void testChildren_withComment() {
        List<VElement<Void>> pluginEls = pomSample().root()
                .get("build").get("plugins").children();
        Assertions.assertEquals(3, pluginEls.size());
    }

    @Test
    void testGet_takeOnlyChildren() {
        String groupId = pomSample().root().get("groupId").text();
        Assertions.assertEquals("org.github.djeang", groupId);
    }

    @Test
    void testGGet_multipleSegment() {
        String parentGroupId = pomSample().root().get("parent").get("groupId").text();
        String parentGroupId2 = pomSample().root().get("parent/groupId").text();
        Assertions.assertEquals(parentGroupId, parentGroupId2);
    }

    @Test
    void testChild() {
        String groupId = pomSample().root()
                .child("groupId").text();
        Assertions.assertEquals("org.github.djeang", groupId);
    }

    @Test
    void testAdd_externalElement() {
        VElement firstPlugin = pomSample().root().get("build/plugins/plugin");

        VDocument newPom = VDocument.of("project");
        newPom.root().get("build/pluginManagement").make().add(firstPlugin);
        Assertions.assertEquals("org.apache.maven.plugins",
                newPom.root().get("build/pluginManagement/plugin/groupId").text());

    }




}

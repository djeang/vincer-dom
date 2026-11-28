import dev.jeka.core.tool.JkPostInit;
import dev.jeka.core.tool.KBean;
import dev.jeka.core.tool.builtins.project.ProjectKBean;

/**
 * Adds an Automatic-Module-Name to the jar manifest, so module-path users get a stable module name:
 * the library targets Java 8 and can't have a module-info. Activated in jeka.properties.
 */
class ModuleNameKBean extends KBean {

    @JkPostInit
    private void postInit(ProjectKBean projectKBean) {
        projectKBean.project.pack.manifestCustomizer.append(manifest ->
                manifest.addMainAttribute("Automatic-Module-Name", "com.github.djeang.vincerdom"));
    }
}

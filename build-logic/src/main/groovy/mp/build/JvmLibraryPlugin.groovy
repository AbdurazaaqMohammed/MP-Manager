package mp.build

import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension

/**
 * Convention plugin for JVM libraries.
 *
 * Applies java-library and Java 17 source and target compatibility.
 * No consumer exists yet. Toolchain pinning stays module-side by design.
 */
class JvmLibraryPlugin implements Plugin<Project> {

    @Override
    void apply(Project project) {
        project.pluginManager.apply('java-library')
        JavaPluginExtension java = project.extensions.getByType(JavaPluginExtension)

        java.sourceCompatibility = JavaVersion.VERSION_17
        java.targetCompatibility = JavaVersion.VERSION_17
    }
}

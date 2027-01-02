package mp.build

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Convention plugin for Android libraries.
 *
 * Applies com.android.library and shared defaults: compileSdk and Java 17
 * compile options. Modules keep their own minSdk, dependencies, and packaging.
 * No consumer exists yet. This plugin is staged for the W6 :feature-re-tools
 * extraction.
 */
class AndroidLibraryPlugin implements Plugin<Project> {

    @Override
    void apply(Project project) {
        project.pluginManager.apply('com.android.library')
        LibraryExtension android = project.extensions.getByType(LibraryExtension)

        android.compileSdk = 37

        android.compileOptions.sourceCompatibility = JavaVersion.VERSION_17
        android.compileOptions.targetCompatibility = JavaVersion.VERSION_17
    }
}

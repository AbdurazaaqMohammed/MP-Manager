package mp.build

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test

/**
 * Convention plugin for Android applications.
 *
 * Applies com.android.application and the app-common defaults: compileSdk,
 * the lint fast-build trio, Java 17 compile options, and unit test tuning.
 * Identity, flavor, signing, native, and packaging config stays module-side.
 */
class AndroidApplicationPlugin implements Plugin<Project> {

    @Override
    void apply(Project project) {
        project.pluginManager.apply('com.android.application')
        ApplicationExtension android = project.extensions.getByType(ApplicationExtension)

        android.compileSdk = 37

        // Keep regular APK builds fast. Release lintVital scans library dependencies.
        android.lint.checkReleaseBuilds = false
        android.lint.checkDependencies = false
        android.lint.abortOnError = false

        android.compileOptions.sourceCompatibility = JavaVersion.VERSION_17
        android.compileOptions.targetCompatibility = JavaVersion.VERSION_17

        // Configure the unit test tasks. AGP creates them as
        // org.gradle.api.tasks.testing.Test instances.
        project.tasks.withType(Test).configureEach { Test task ->
            task.maxHeapSize = "2g"
            // Use up to eight parallel forks on large hosts. Small CI runners stay single-fork.
            task.maxParallelForks = Math.max(1, Math.min(8, Runtime.runtime.availableProcessors().intdiv(4)))
        }
    }
}

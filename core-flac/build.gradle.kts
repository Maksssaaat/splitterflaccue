plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.splitter.flaccue.flac"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")

        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_static",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
                )
                cFlags += listOf("-O2", "-fvisibility=hidden")
            }
        }

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

// Host native library build for JVM unit tests so real libFLAC C code is tested
// on generated 16/44.1, 24/96, and 24/192 FLAC files during `./gradlew test`.
val hostNativeBuildDir = layout.buildDirectory.dir("host-native")
val buildHostNativeLib by tasks.registering {
    val srcDir = layout.projectDirectory.dir("src/main/cpp")
    inputs.dir(srcDir)
    outputs.dir(hostNativeBuildDir)
    doLast {
        val buildDir = hostNativeBuildDir.get().asFile
        buildDir.mkdirs()
        exec {
            commandLine(
                "cmake",
                "-S", srcDir.asFile.absolutePath,
                "-B", buildDir.absolutePath,
                "-DBUILD_HOST_TEST_LIB=ON",
                "-DCMAKE_BUILD_TYPE=Release"
            )
        }
        exec {
            commandLine("cmake", "--build", buildDir.absolutePath, "--target", "flaccue_native", "--parallel")
        }
    }
}

tasks.withType<Test>().configureEach {
    dependsOn(buildHostNativeLib)
    doFirst {
        val libDir = hostNativeBuildDir.get().asFile.absolutePath
        systemProperty("flaccue.native.lib.dir", libDir)
    }
}

dependencies {
    api(project(":core-cue"))
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}

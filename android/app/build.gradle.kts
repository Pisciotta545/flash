import java.util.Properties
import java.io.FileInputStream

plugins {
    id("com.android.application")
    id("kotlin-android")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

// Lee las credenciales de firma desde android/key.properties (fuera del control de
// versiones). Si el archivo no existe todavía, el build de release cae a las claves
// de debug para que el proyecto siga compilando hasta generar el keystore (ver G2).
val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("key.properties")
val hasReleaseKeystore = keystorePropertiesFile.exists()
if (hasReleaseKeystore) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

android {
    namespace = "com.velocidad.flash"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = JavaVersion.VERSION_17.toString()
    }

    defaultConfig {
        applicationId = "com.velocidad.flash"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = flutter.minSdkVersion
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
            }
        }
    }

    buildTypes {
        release {
            // Firma con el keystore propio si key.properties existe; si no, usa debug
            // para no bloquear el build local (NO subir a Play firmado con debug).
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            // G8: reduce el tamaño del .aab quitando código y recursos no usados.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

}

flutter {
    source = "../.."
}

// --------------------------------------------------------------------------
// Nombrado de artefactos de distribución (regla: <NombreApp>-v<versión>.apk).
//
// Flutter necesita que el APK quede en build/app/outputs/flutter-apk/ con su
// nombre por defecto (app-debug.apk / app-release.apk): `flutter build apk`,
// `flutter run` y `flutter install` buscan ese nombre exacto y fallan si no
// está, así que NO se toca outputFileName ni se interviene assembleDebug/
// assembleRelease. En su lugar, estas tareas corren DESPUÉS del build normal
// y dejan una copia con el nombre correcto en build/app/outputs/dist/.
//
// Uso (desde android/, luego de un build normal):
//   flutter build apk --debug   &&  ./gradlew packageDistDebug
//   flutter build apk --release &&  ./gradlew packageDistRelease
// --------------------------------------------------------------------------

val appDisplayName = "Transferencias Flash"

// Lee la versión desde pubspec.yaml (nunca hardcodeada) y descarta el build
// number (todo lo que sigue al "+"), igual que versionName en Flutter.
fun readPubspecVersionName(): String {
    val pubspecFile = rootProject.file("../pubspec.yaml")
    val versionLine = pubspecFile.readLines().first { it.trim().startsWith("version:") }
    return versionLine.substringAfter("version:").trim().substringBefore("+").trim()
}

fun registerPackageDistTask(taskName: String, assembleTaskName: String, sourceApkName: String, nameSuffix: String) {
    tasks.register(taskName) {
        group = "distribution"
        description = "Copia el APK ya generado por $assembleTaskName con el nombre final de distribución."
        dependsOn(assembleTaskName)
        doLast {
            val sourceApk = layout.buildDirectory.file("outputs/flutter-apk/$sourceApkName").get().asFile
            if (!sourceApk.exists()) {
                throw GradleException(
                    "No se encontró $sourceApk. Corré primero 'flutter build apk' " +
                        "(o flutter run/install) para generar el APK antes de usar $taskName."
                )
            }
            val versionName = readPubspecVersionName()
            val distDir = layout.buildDirectory.dir("outputs/dist").get().asFile
            distDir.mkdirs()
            val targetApk = File(distDir, "$appDisplayName-v$versionName$nameSuffix.apk")
            sourceApk.copyTo(targetApk, overwrite = true)
            println("Generado: ${targetApk.absolutePath}")
        }
    }
}

registerPackageDistTask("packageDistDebug", "assembleDebug", "app-debug.apk", "-debug")
registerPackageDistTask("packageDistRelease", "assembleRelease", "app-release.apk", "")

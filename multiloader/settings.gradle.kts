// Bino's Mods - build MULTILOADER / MULTIVERSAO (02/12/2026, comecando pelo Mining).
// Um codigo so (src/) gera um .jar para cada "versao-loader" listada abaixo. Partes que mudam de uma versao/loader
// para outra ficam marcadas no codigo com comentarios do Stonecutter:  //? if fabric {  ...  //?}
// Ferramentas: Stonecutter (varias versoes) + Stonecraft (monta o Architectury Loom de cada versao).
// Este build e' SEPARADO do projeto principal (NeoForge 1.21.1): abrir esta pasta como projeto Gradle proprio.
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.kikugie.dev/releases")
        maven("https://maven.kikugie.dev/snapshots")
        maven("https://maven.fabricmc.net/")
        maven("https://maven.architectury.dev")
        maven("https://maven.minecraftforge.net")
        maven("https://maven.neoforged.net/releases/")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("gg.meza.stonecraft") version "1.10.14"
    id("dev.kikugie.stonecutter") version "0.9.8"
}

stonecutter {
    centralScript = "build.gradle.kts"
    kotlinController = true
    shared {
        fun minecraft(version: String, vararg loaders: String) {
            loaders.forEach { loader -> version("$version-$loader", version) }
        }
        // Fase 0: so as versoes que o Stonecraft monta direto. 1.21.11 e 26.x entram depois (26.x vai num build a parte).
        minecraft("1.20.1", "fabric", "forge")
        minecraft("1.21.1", "fabric", "forge", "neoforge")

        // a versao "de trabalho": o codigo em src/ fica escrito do jeito desta versao
        vcsVersion = "1.21.1-neoforge"
    }
    create(rootProject)
}

rootProject.name = "binos-mods-multiloader"

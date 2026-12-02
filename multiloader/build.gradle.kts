// Roda uma vez para cada "versao-loader" (ex.: 1.21.1-fabric). O Stonecraft cuida do Minecraft, do loader e dos
// mapeamentos (nomes oficiais da Mojang em todos). Gera binosmining-<loader>-<versao>-<versao do mod>.jar.
import gg.meza.stonecraft.mod

plugins {
    id("gg.meza.stonecraft")
}

val modLoader = project.name.substringAfterLast('-')
val modMinecraft = project.name.substringBeforeLast('-')

group = providers.gradleProperty("mod.group").get()
version = providers.gradleProperty("mod.version").get()
base {
    archivesName.set("binosmining-$modLoader-$modMinecraft")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

// pack.mcmeta com o numero certo de cada versao
val packFormat = when {
    project.name.startsWith("1.20.1-") -> 15
    project.name.startsWith("1.21.1-") -> 34
    else -> error("Falta o pack_format de ${project.name}")
}

tasks.processResources {
    val packMetadata = layout.buildDirectory.file("resources/main/pack.mcmeta")
    outputs.file(packMetadata)
    doLast {
        packMetadata.get().asFile.writeText(
            "{\n  \"pack\": {\n    \"description\": \"Bino's Mining resources\",\n    \"pack_format\": $packFormat\n  }\n}\n"
        )
    }
}

modSettings {
    clientOptions {
        narrator = false
        musicVolume = 0.0
    }
}

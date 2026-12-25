package com.calc3d.app.data

import com.calc3d.app.domain.ColorNames

/** Como o projeto entrou na coleção em que está. Só o que a sincronização pôs pode ser tirado por ela. */
object CollectionOrigin {
    const val MANUAL = 0
    const val SYNC = 1
    /** Projeto criado pela sincronização antes de o app guardar a origem: vira SYNC quando for visto na coleção do MakerWorld. */
    const val UNKNOWN = -1
}

/** id da coleção num link do MakerWorld (".../collections/123-nome"). */
fun mwCollectionId(url: String): String? = Regex("/collections/(\\d+)").find(url)?.groupValues?.get(1)

/** Regras de vínculo entre as coleções do app e as do MakerWorld. */
object CollectionSync {
    /** Coleção do app já vinculada a este link. */
    fun linked(all: List<ProjectCollection>, url: String): ProjectCollection? =
        mwCollectionId(url)?.let { id -> all.firstOrNull { mwCollectionId(it.sourceUrl) == id } }

    /** Coleção só do app com o mesmo nome de uma do MakerWorld ainda não vinculada: precisa perguntar antes de mesclar. */
    fun sameName(all: List<ProjectCollection>, url: String, title: String): ProjectCollection? =
        if (linked(all, url) != null) null
        else all.firstOrNull { it.sourceUrl.isBlank() && ColorNames.normalize(it.description) == ColorNames.normalize(title) }

    /**
     * Ao mesclar um backup: a coleção do app que é a mesma do backup. Vale o mesmo link do MakerWorld ou o mesmo nome,
     * desde que não estejam vinculadas a links diferentes; entre duas de mesmo nome, prefere a do mesmo tipo (só do app).
     */
    fun matching(local: List<ProjectCollection>, c: ProjectCollection): ProjectCollection? {
        linked(local, c.sourceUrl)?.let { return it }
        val named = local.filter { it.description.trim().lowercase() == c.description.trim().lowercase() }
        return named.firstOrNull { it.sourceUrl.isBlank() } ?: named.firstOrNull().takeIf { c.sourceUrl.isBlank() }
    }

    /** Projetos que a sincronização tinha posto na coleção e não estão mais nela no MakerWorld. */
    fun leaving(projects: List<Project>, collectionId: Long, modelIds: Set<Long>): List<Project> = projects.filter { p ->
        p.collectionId == collectionId && p.collectionOrigin == CollectionOrigin.SYNC &&
            com.calc3d.app.util.makerWorldModelId(p.makerWorldUrl).let { it != null && it !in modelIds }
    }

    /** Backups de antes da origem: mesma regra da atualização do banco (MIGRATION_8_9). */
    fun withLegacyOrigin(p: Project, linkedCollections: Set<Long>): Project =
        if (p.tags == "makerworld" && p.collectionId in linkedCollections) p.copy(collectionOrigin = CollectionOrigin.UNKNOWN) else p
}

/** Muda o projeto de coleção pela mão do usuário. Se a coleção é a mesma, a origem continua como estava. */
fun Project.placedIn(collection: Long): Project =
    if (collection == collectionId) this else copy(collectionId = collection, collectionOrigin = CollectionOrigin.MANUAL)

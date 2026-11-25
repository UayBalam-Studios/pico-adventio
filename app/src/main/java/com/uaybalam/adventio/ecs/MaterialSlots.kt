package com.uaybalam.adventio.ecs

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial

/** A material in a loaded model: the [entity] whose ModelComponent holds it, its [index] there, and the [material]. */
data class MaterialSlot(val entity: Entity, val index: Int, val material: Material) {
    /** Puts [replacement] in this slot. A loaded copy's materials are its own, so other copies of the model keep theirs. */
    fun put(replacement: Material) {
        requireNotNull(entity.components.get<ModelComponent>()).materials[index] = replacement
    }
}

/**
 * Finding a loaded model's materials by name (2026-11-24, from PropDisplays): the props' screens and halos, and Rukul's
 * baked fire, which the Editor's fire layer replaces. Main thread only.
 */
object MaterialSlots {
    /** Every material slot in [model] and its descendants, in tree order. */
    fun all(model: Entity): List<MaterialSlot> =
        descendants(model).flatMap { entity ->
            val materials = entity.components.get<ModelComponent>()?.materials ?: return@flatMap emptyList()
            (0 until materials.size).map { i -> MaterialSlot(entity, i, materials[i]) }
        }

    /** The first slot holding the material named [name], or null. */
    fun named(
        model: Entity,
        name: String,
    ): MaterialSlot? = all(model).firstOrNull { nameOf(it.material) == name }

    /** Every material's name in [model], for the logs. */
    fun names(model: Entity): String = all(model).joinToString("|") { nameOf(it.material) }

    fun nameOf(material: Material): String =
        when (material) {
            is PhysicallyBasedMaterial -> material.getName()
            is ShaderGraphMaterial -> material.getName()
            is UnlitMaterial -> material.getName()
            else -> ""
        }

    fun descendants(entity: Entity): List<Entity> = listOf(entity) + entity.getChildren().flatMap { descendants(it) }
}

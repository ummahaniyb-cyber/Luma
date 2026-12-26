package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class FilterParams(
    val exposure: Float = 0f,     // -1f .. 1f  (brightness offset)
    val contrast: Float = 0f,     // -1f .. 1f  (scales contrast around mid-grey)
    val saturation: Float = 0f,   // -1f .. 1f  (-1 = B&W, 0 = normal, +1 = vivid)
    val warmth: Float = 0f,       // -1f .. 1f  (cool blue .. warm amber)
    val tint: Float = 0f,         // -1f .. 1f  (green .. magenta)
    val fade: Float = 0f,         //  0f .. 1f  (matte lifted blacks)
    val vignette: Float = 0f,     //  0f .. 1f  (edge darkening)
) {
    val isIdentity: Boolean
        get() = exposure == 0f && contrast == 0f && saturation == 0f &&
            warmth == 0f && tint == 0f && fade == 0f && vignette == 0f

    fun scaled(intensity: Float): FilterParams {
        val t = intensity.coerceIn(0f, 1f)
        return FilterParams(
            exposure = exposure * t,
            contrast = contrast * t,
            saturation = saturation * t,
            warmth = warmth * t,
            tint = tint * t,
            fade = fade * t,
            vignette = vignette * t,
        )
    }
}

@Immutable
data class FilterPreset(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val params: FilterParams,
    val sortOrder: Int = 0,
)

object BuiltInFilters {
    val ORIGINAL = FilterPreset(
        id = "builtin_original",
        name = "Original",
        isBuiltIn = true,
        params = FilterParams(),
        sortOrder = 0,
    )

    val ALL: List<FilterPreset> = listOf(
        ORIGINAL,
        FilterPreset(
            id = "builtin_portra",
            name = "Solstice",
            isBuiltIn = true,
            params = FilterParams(
                exposure = 0.08f,
                contrast = 0.08f,
                saturation = 0.12f,
                warmth = 0.24f,
                tint = 0.04f,
                fade = 0.14f,
                vignette = 0.12f,
            ),
            sortOrder = 1,
        ),
        FilterPreset(
            id = "builtin_kodak",
            name = "Gold 200",
            isBuiltIn = true,
            params = FilterParams(
                exposure = 0.05f,
                contrast = 0.18f,
                saturation = 0.28f,
                warmth = 0.34f,
                tint = -0.04f,
                fade = 0.06f,
                vignette = 0.18f,
            ),
            sortOrder = 2,
        ),
        FilterPreset(
            id = "builtin_cine",
            name = "Kino Teal",
            isBuiltIn = true,
            params = FilterParams(
                exposure = -0.06f,
                contrast = 0.26f,
                saturation = 0.08f,
                warmth = -0.28f,
                tint = -0.10f,
                fade = 0.10f,
                vignette = 0.36f,
            ),
            sortOrder = 3,
        ),
        FilterPreset(
            id = "builtin_velvet",
            name = "Velvet",
            isBuiltIn = true,
            params = FilterParams(
                exposure = 0.02f,
                contrast = 0.12f,
                saturation = -0.18f,
                warmth = 0.10f,
                tint = 0.16f,
                fade = 0.28f,
                vignette = 0.22f,
            ),
            sortOrder = 4,
        ),
        FilterPreset(
            id = "builtin_mono",
            name = "Noir 400",
            isBuiltIn = true,
            params = FilterParams(
                exposure = 0.04f,
                contrast = 0.42f,
                saturation = -1.0f,
                warmth = 0f,
                tint = 0f,
                fade = 0.12f,
                vignette = 0.32f,
            ),
            sortOrder = 5,
        ),
        FilterPreset(
            id = "builtin_silver",
            name = "Silver",
            isBuiltIn = true,
            params = FilterParams(
                exposure = 0.12f,
                contrast = 0.10f,
                saturation = -1.0f,
                warmth = 0f,
                tint = 0f,
                fade = 0.24f,
                vignette = 0.14f,
            ),
            sortOrder = 6,
        ),
        FilterPreset(
            id = "builtin_arctic",
            name = "Arctic",
            isBuiltIn = true,
            params = FilterParams(
                exposure = 0.10f,
                contrast = 0.14f,
                saturation = -0.22f,
                warmth = -0.38f,
                tint = 0.05f,
                fade = 0.15f,
                vignette = 0.12f,
            ),
            sortOrder = 7,
        ),
        FilterPreset(
            id = "builtin_ember",
            name = "Ember",
            isBuiltIn = true,
            params = FilterParams(
                exposure = -0.04f,
                contrast = 0.28f,
                saturation = 0.36f,
                warmth = 0.42f,
                tint = 0.14f,
                fade = 0.04f,
                vignette = 0.38f,
            ),
            sortOrder = 8,
        ),
    )
}

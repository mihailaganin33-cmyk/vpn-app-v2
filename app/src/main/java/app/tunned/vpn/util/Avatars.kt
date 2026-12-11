package app.tunned.vpn.util

import app.tunned.vpn.R

data class Avatar(val id: String, val title: String, val res: Int)

object Avatars {
    val all = listOf(
        Avatar("Avatar1", "Orbit · Black", R.drawable.avatar_1),
        Avatar("Avatar2", "Orbit · White", R.drawable.avatar_2),
        Avatar("Avatar3", "Orbit · Blue", R.drawable.avatar_3),
        Avatar("Avatar4", "Shield · Black", R.drawable.avatar_4),
        Avatar("Avatar5", "Shield · White", R.drawable.avatar_5),
        Avatar("Avatar6", "Ring · Blue", R.drawable.avatar_6),
    )

    fun of(id: String): Avatar = all.firstOrNull { it.id == id } ?: all[0]
}

package com.tambal_ban.auth.ui

import android.widget.TextView
import coil.load
import com.tambal_ban.R
import com.tambal_ban.databinding.ViewInitialAvatarBinding

/** Name, email and picture of the signed-in person, as Profil and Kelola akun show them. */
fun showPerson(
    name: String?, email: String, photo: String?,
    tvName: TextView, tvEmail: TextView, avatar: ViewInitialAvatarBinding
) {
    val shown = name?.trim().orEmpty()
    tvName.text = shown.ifEmpty { tvName.context.getString(R.string.title_profile) }
    tvEmail.text = email
    avatar.tvInitial.text = shown.ifEmpty { email }.take(1).uppercase()
    avatar.ivAvatar.load(photo?.takeIf { it.isNotEmpty() }) // the initial shows through until then
}

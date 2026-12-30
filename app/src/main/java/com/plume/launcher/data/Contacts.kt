package com.plume.launcher.data

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract

/** Un contact trouvé par la recherche ; [uri] ouvre sa fiche. */
data class Contact(val name: String, val uri: Uri)

/** Cherche dans les contacts du téléphone, si l'utilisateur l'a permis. Rien n'est gardé ni envoyé. */
object Contacts {
    fun search(context: Context, query: String, max: Int = 3): List<Contact> {
        if (query.length < 2 || !context.hasPermission(Manifest.permission.READ_CONTACTS)) return emptyList()
        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(query))
        val fields = arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
        // Les favoris d'abord.
        val order = "${ContactsContract.Contacts.STARRED} DESC, ${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC"
        return runCatching {
            context.contentResolver.query(uri, fields, null, null, order)?.use { c ->
                buildList {
                    while (c.moveToNext() && size < max) {
                        val name = c.getString(2)?.ifBlank { null } ?: continue
                        add(Contact(name, ContactsContract.Contacts.getLookupUri(c.getLong(0), c.getString(1))))
                    }
                }
            }
        }.getOrNull().orEmpty()
    }
}

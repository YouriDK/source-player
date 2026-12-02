package com.source.player.data.files

/** Pure naming rules shared by the Folders tab's move / delete operations. */
object FileNames {

    /**
     * [name] if no entry of [taken] already uses it (case-insensitive: Freebox disks are
     * often FAT/exFAT/NTFS), else the first free "name (n).ext" — "song.flac" →
     * "song (1).flac", folder "Vol. 2" → "Vol. 2 (1)" (a folder has no extension). A
     * leading dot is not an extension separator (".hidden" → ".hidden (1)").
     */
    fun uniqueName(name: String, taken: Set<String>, isDirectory: Boolean): String {
        val lowerTaken = taken.mapTo(HashSet()) { it.lowercase() }
        if (name.lowercase() !in lowerTaken) return name
        val (stem, ext) = splitExtension(name, isDirectory)
        var n = 1
        while (true) {
            val candidate = "$stem ($n)$ext"
            if (candidate.lowercase() !in lowerTaken) return candidate
            n++
        }
    }

    /**
     * [name] as (stem, extension with its dot): "song.flac" → ("song", ".flac"). A folder
     * has no extension, and neither a leading nor a trailing dot starts one.
     */
    fun splitExtension(name: String, isDirectory: Boolean): Pair<String, String> {
        val dot = name.lastIndexOf('.')
        val splitExt = !isDirectory && dot > 0 && dot < name.length - 1
        return if (splitExt) name.substring(0, dot) to name.substring(dot) else name to ""
    }

    /**
     * Names [entries] (name, isDirectory) take in a trash folder that already holds
     * [trashNames]. An entry keeps its name when the trash doesn't have it; otherwise it
     * gets a " (n)" suffix that is free both in the trash and among [siblingNames] (the
     * entry is renamed in place before moving, next to its siblings).
     */
    fun trashNames(
        entries: List<Pair<String, Boolean>>,
        trashNames: Set<String>,
        siblingNames: Set<String>,
    ): List<String> {
        val inTrash = trashNames.mapTo(HashSet()) { it.lowercase() }
        val used = HashSet<String>()
        return entries.map { (name, isDirectory) ->
            val target = if (name.lowercase() !in inTrash && name.lowercase() !in used) {
                name
            } else {
                uniqueName(name, trashNames + siblingNames + used, isDirectory)
            }
            used += target.lowercase()
            target
        }
    }

    /**
     * Why [name] (already trimmed) can't be given to a new folder or to a renamed file or
     * folder, or null when it can.
     * Stricter than Linux alone: Freebox disks are often exFAT/NTFS and get read from
     * Windows and macOS. A leading dot is refused because dot entries are hidden from
     * the Folders browser: the entry would vanish as soon as it is named.
     */
    fun folderNameProblem(name: String): String? =
        when {
            name.isBlank() -> "Enter a name"
            name.any { it in FORBIDDEN_CHARS || it.code < 0x20 } -> "A name can't contain \\ / : * ? \" < > |"
            name.startsWith('.') -> "A name can't start with a dot"
            name.endsWith('.') -> "A name can't end with a dot"
            name.toByteArray().size > MAX_NAME_BYTES -> "This name is too long"
            else -> null
        }

    private const val FORBIDDEN_CHARS = "\\/:*?\"<>|"
    private const val MAX_NAME_BYTES = 255

    /** True when [a] and [b] name the same entry on a case-insensitive disk. */
    fun sameName(a: String, b: String): Boolean = a.equals(b, ignoreCase = true)
}

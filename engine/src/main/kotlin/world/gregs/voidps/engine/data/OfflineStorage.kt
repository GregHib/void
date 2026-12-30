package world.gregs.voidps.engine.data

/**
 * Changes accounts which aren't logged in by loading, editing and saving them back to [storage]
 */
class OfflineStorage(private val storage: Storage) {

    // Shared by accounts with the same remainder, one for each account would never be cleaned up
    private val locks = Array(64) { Any() }

    /**
     * One at a time for each account, otherwise a change made between loading and saving would be undone
     * @return the edited save, or null if no account named [accountName] exists
     */
    fun edit(accountName: String, change: (PlayerSave) -> PlayerSave): PlayerSave? = synchronized(locks[accountName.lowercase().hashCode().mod(locks.size)]) {
        val save = storage.load(accountName) ?: return null
        val edited = change(save)
        storage.save(listOf(edited))
        return edited
    }
}

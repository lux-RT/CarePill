# Task 13: Local backup and restore

Implemented versioned local `.carepill` export, preview, and overwrite restore.

Round 1 fixes: permission refresh retains pending restore state; preview URI belongs to the ViewModel; the codec classifies any parsed non-v1 version before v1 field validation, rejects unknown v1 keys, and suppresses debug decode context; export and import share a 10 MiB bound; restore creates then removes a private temporary snapshot, treats all post-commit cleanup/reconcile failures as a truthful restored-with-warning result, and rethrows coroutine cancellation.

Verification: codec unit tests and debug compilation were run; instrumentation compilation remains required where no device is attached.

Round 2 fixes: `ReminderOperationGate` is application-scoped and injected into both restore and the default coordinator. Every public coordinator mutation is gated; internal unlocked variants prevent nested reconciliation from re-entering the mutex. Restore holds the same gate from old-event capture through replacement, best-effort alarm/presentation cleanup, and RESTORE reconciliation.

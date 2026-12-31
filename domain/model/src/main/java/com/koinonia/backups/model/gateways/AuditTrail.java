package com.koinonia.backups.model.gateways;

import com.koinonia.backups.model.BackupEvent;

/** The second evidence, outside of the database: changing one does not hide the other. */
public interface AuditTrail {
    /** It never fails: the first evidence is already written, and says so itself when this one could not be. */
    void keep(BackupEvent event);
}

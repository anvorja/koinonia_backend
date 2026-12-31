package com.koinonia.backups.files;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

/**
 * @param command     starts pg_dump. The image brings it; without it there are no copies, and the rest works
 * @param host        of the database, as pg_dump sees it. Empty to take it from the address of the application
 * @param certificate public half of the key that opens the copies. The private one is never here
 * @param auditGroup  log of AWS for the second evidence. Empty in development
 * @param longest     CloudFront waits 30 seconds for an answer
 */
@ConfigurationProperties("koinonia.backups")
record BackupProperties(List<String> command, String host, Resource certificate, String auditGroup, String auditRegion,
                        Duration longest) {
}

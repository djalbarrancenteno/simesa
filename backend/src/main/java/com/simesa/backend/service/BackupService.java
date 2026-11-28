package com.simesa.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

import jakarta.annotation.PostConstruct;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.*;

/**
 * Servicio de respaldos automáticos usando Spring @Scheduled (CH-M01-07 / RNF-10).
 * <p>
 * Provee dos tipos de backup según la configuración en application.properties:
 * - Backup incremental horario (cada hora, RPO < 1 hora)
 * - Backup full diario a las 03:00 (RTO < 15 minutos)
 * <p>
 * Ejecuta pg_dump vía ProcessBuilder para generar dumps comprimidos de la base
 * de datos PostgreSQL (diseño heredado; desactivado en este despliegue H2).
 * Los archivos se nombran según el patrón:
 * incremental_YYYYMMDD_HHmmss.json.gz y full_YYYYMMDD_HHmmss.sql.gz.
 * <p>
 * Para la base H2 del despliegue LAN (perfil prod) existe el respaldo nativo
 * {@code BACKUP TO} (executeH2FileBackup): genera {@code simesa_YYYYMMDD_HHmmss.zip}
 * en el directorio de backups, transaccionalmente válido sin detener el servidor,
 * con retención por días según {@code backup.retention-days}.
 */
@Service
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);

    @Value("${backup.enabled:true}")
    private boolean enabled;

    @Value("${backup.dir:backups}")
    private String backupDir;

    @Value("${backup.pg-dump-path:pg_dump}")
    private String pgDumpPath;

    @Value("${backup.retention-days:30}")
    private int retentionDays;

    @Value("${backup.incremental-cron:0 0 * * * *}")
    private String incrementalCron;

    @Value("${backup.full-cron:0 0 3 * * *}")
    private String fullCron;

    /** Respaldo nativo H2 (BACKUP TO): activo solo en perfil prod (RNF-10). */
    @Value("${backup.h2-enabled:false}")
    private boolean h2Enabled;

    /** Ruta del archivo de base H2 (relativa al directorio de trabajo). */
    @Value("${backup.h2-db-path:data/simesa.mv.db}")
    private String h2DbPath;

    /** Cron del respaldo H2 horario (RPO < 1 hora). */
    @Value("${backup.h2-cron:0 0 * * * *}")
    private String h2Cron;

    /**
     * Acceso JDBC a la misma base H2 configurada: la instrucción BACKUP TO se
     * ejecuta en sesión y produce un .zip transaccionalmente válido.
     */
    private final JdbcTemplate jdbcTemplate;

    private Path backupBaseDir;

    public BackupService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Inicializa el directorio de backups al inicio de la aplicación.
     */
    @PostConstruct
    public void init() {
        backupBaseDir = Paths.get(backupDir).toAbsolutePath().normalize();
        if (enabled) {
            try {
                Files.createDirectories(backupBaseDir);
                // Limpiar backups antiguos al iniciar
                cleanupOldBackups();
            } catch (IOException e) {
                throw new RuntimeException("No se pudo crear el directorio de backups: " + backupBaseDir, e);
            }
        }
    }

    /**
     * Ejecuta backup incremental horario.
     * Se programa con el cron definido en application.properties (por defecto: cada hora en el minuto 0).
     * Ejecuta pg_dump con formato personalizado (-Fc) para generar dump comprimido.
     * Respeta la retención de {@code retention-days} archivos.
     * RPO < 1 hora.
     */
    @Scheduled(cron = "${backup.incremental-cron:0 0 * * * *}")
    public void executeIncrementalBackup() {
        if (!enabled) {
            return;
        }
        try {
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            Path backupFile = backupBaseDir.resolve("incremental_" + timestamp + ".json.gz");

            // Ejecutar pg_dump para generar dump comprimido de la base de datos
            ProcessBuilder pb = new ProcessBuilder(pgDumpPath, "-Fc", "simesa_db");
            pb.environment().put("PGUSER", "postgres");
            pb.environment().put("PGHOST", "localhost");
            pb.redirectErrorStream(true);
            Process process = pb.start();

            // Copiar la salida del proceso al archivo de backup
            try (OutputStream out = Files.newOutputStream(backupFile)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = process.getInputStream().read(buffer)) != -1) {
                    out.write(buffer, 0, bytesRead);
                }
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                String errorOutput;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getErrorStream()))) {
                    StringBuilder errors = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        errors.append(line).append("\n");
                    }
                    errorOutput = errors.toString();
                }
                throw new RuntimeException("pg_dump falló con código de salida: " + exitCode + ". Error: " + errorOutput);
            }

            // Verificación de integridad: calcular checksum SHA-256
            String checksum = computeChecksum(backupFile);
            System.out.println("Backup incremental ejecutado: " + backupFile + ", checksum SHA-256: " + checksum);
            cleanupOldBackups();
        } catch (IOException | InterruptedException e) {
            System.err.println("Error executing incremental backup: " + e.getMessage());
            Thread.currentThread().interrupt();
            throw new RuntimeException("Error en backup incremental", e);
        }
    }

    /**
     * Ejecuta backup full diario.
     * Se programa a las 03:00 por la mañana (o el cron definido).
     * Ejecuta pg_dump con formato personalizado (-Fc) para generar dump comprimido.
     * Este es el backup de recuperación ante desastres (RTO < 15 minutos).
     */
    @Scheduled(cron = "${backup.full-cron:0 0 3 * * *}")
    public void executeFullBackup() {
        if (!enabled) {
            return;
        }
        try {
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            Path backupFile = backupBaseDir.resolve("full_" + timestamp + ".sql.gz");

            // Ejecutar pg_dump para generar dump comprimido de la base de datos
            ProcessBuilder pb = new ProcessBuilder(pgDumpPath, "-Fc", "simesa_db");
            pb.environment().put("PGUSER", "postgres");
            pb.environment().put("PGHOST", "localhost");
            pb.redirectErrorStream(true);
            Process process = pb.start();

            // Copiar la salida del proceso al archivo de backup
            try (OutputStream out = Files.newOutputStream(backupFile)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = process.getInputStream().read(buffer)) != -1) {
                    out.write(buffer, 0, bytesRead);
                }
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                String errorOutput;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getErrorStream()))) {
                    StringBuilder errors = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        errors.append(line).append("\n");
                    }
                    errorOutput = errors.toString();
                }
                throw new RuntimeException("pg_dump falló con código de salida: " + exitCode + ". Error: " + errorOutput);
            }

            // Verificación de integridad: calcular checksum SHA-256
            String checksum = computeChecksum(backupFile);
            System.out.println("Backup full ejecutado: " + backupFile + ", checksum SHA-256: " + checksum);
            cleanupOldBackups();
        } catch (IOException | InterruptedException e) {
            System.err.println("Error executing full backup: " + e.getMessage());
            Thread.currentThread().interrupt();
            throw new RuntimeException("Error en backup full", e);
        }
    }

    /**
     * Respaldo consistente de H2 con la instrucción nativa {@code BACKUP TO}
     * (RNF-10, hallazgo A-2 de la auditoría de seguridad). Solo activo con
     * {@code backup.h2-enabled=true} (perfil prod): no depende de red ni de
     * ejecutables externos.
     * <p>
     * A diferencia de la copia directa del archivo {@code .mv.db} en caliente
     * (inconsistente si había transacciones en vuelo), {@code BACKUP TO} se
     * ejecuta en sesión contra la base y genera un {@code .zip} transaccionalmente
     * válido SIN detener el servidor. H2 añade automáticamente la extensión
     * {@code .zip} al nombre indicado. Archivo de salida:
     * {@code simesa_YYYYMMDD_HHmmss.zip} en {@code backup.dir}, con retención
     * según {@code retention-days}. Para restaurar: detener el servidor,
     * descomprimir el .zip sobre {@code data/} y volver a iniciar.
     */
    @Scheduled(cron = "${backup.h2-cron:0 0 * * * *}")
    public void executeH2FileBackup() {
        if (!h2Enabled) {
            return;
        }
        try {
            Path dbFile = Paths.get(h2DbPath).toAbsolutePath().normalize();
            if (!Files.isRegularFile(dbFile)) {
                log.warn("Backup H2 omitido: no existe la base de datos {} "
                        + "(¿se arrancó el servidor desde deploy/?). Verifique la propiedad "
                        + "backup.h2-db-path.", dbFile);
                return;
            }
            Files.createDirectories(backupBaseDir);
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            // H2 BACKUP TO añade automáticamente la extensión .zip al nombre.
            String backupTarget = backupBaseDir.resolve("simesa_" + timestamp + ".zip")
                    .toString().replace('\\', '/');
            jdbcTemplate.execute("BACKUP TO '" + backupTarget + "'");
            Path zipFile = backupBaseDir.resolve("simesa_" + timestamp + ".zip");
            if (!Files.isRegularFile(zipFile)) {
                log.error("Backup H2 fallido: H2 no generó el archivo {}. "
                        + "Revise el log de H2 y los permisos de escritura en {}.", zipFile, backupBaseDir);
                return;
            }
            log.info("Backup H2 ejecutado con éxito (BACKUP TO nativo, transaccionalmente válido): "
                    + "{} ({} bytes). Retención configurada: {} días.", zipFile, sizeOf(zipFile), retentionDays);
            cleanupOldBackups();
        } catch (Exception e) {
            // Mensaje accionable: el siguiente intento ocurre en el próximo ciclo del cron.
            log.error("Backup H2 fallido: no se pudo generar el respaldo con BACKUP TO. "
                            + "Verifique que el directorio de respaldos ({}) sea escribible y que la base "
                            + "H2 esté accesible. Causa: {}",
                    backupBaseDir, e.getMessage(), e);
        }
    }

    /** Tamaño en bytes de un archivo (0 si no se puede leer). */
    private long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return 0L;
        }
    }

    /**
     * Computa el checksum SHA-256 de un archivo y lo devuelve en hexadecimal.
     */
    private String computeChecksum(Path file) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream is = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = is.read(buffer)) != -1) {
                    digest.update(buffer, 0, bytesRead);
                }
            }
            byte[] hashBytes = digest.digest();
            StringBuilder hexString = new StringBuilder();
            for (byte b : hashBytes) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (IOException | NoSuchAlgorithmException e) {
            System.err.println("Error computing checksum for " + file + ": " + e.getMessage());
            return "checksum-error";
        }
    }

    /**
     * Elimina backups antiguos basándose en la retención (retention-days).
     * Se ejecuta después de cada backup para mantener el disco limpio.
     * Elimina archivos que empiezan con "incremental_" o "full_" mayores a retention-days.
     */
    private void cleanupOldBackups() {
        if (backupBaseDir == null || !Files.exists(backupBaseDir)) {
            return;
        }
        try {
            long now = System.currentTimeMillis();
            try (var stream = Files.list(backupBaseDir)) {
                stream.filter(path -> {
                    String fileName = path.getFileName().toString();
                    return Files.isRegularFile(path) && (fileName.startsWith("incremental_") || fileName.startsWith("full_") || fileName.startsWith("simesa_"));
                })
                        .forEach(path -> {
                            try {
                                long fileTime = Files.getLastModifiedTime(path).to(TimeUnit.MILLISECONDS);
                                if (now - fileTime > retentionDays * 24L * 60 * 60 * 1000) {
                                    Files.delete(path);
                                    System.out.println("Backup viejo eliminado: " + path);
                                }
                            } catch (IOException e) {
                                System.err.println("No se pudo eliminar backup antiguo: " + path);
                            }
                        });
            }
        } catch (IOException e) {
            System.err.println("Error during backup cleanup: " + e.getMessage());
        }
    }

    /**
     * Obtiene la configuración actual de backups para documentación.
     *
     * @return mapa con propiedades de backup
     */
    public Map<String, String> getConfig() {
        Map<String, String> config = new HashMap<>();
        config.put("enabled", String.valueOf(enabled));
        config.put("backupDir", backupDir);
        config.put("pgDumpPath", pgDumpPath);
        config.put("retentionDays", String.valueOf(retentionDays));
        config.put("incrementalCron", incrementalCron);
        config.put("fullCron", fullCron);
        return config;
    }
}
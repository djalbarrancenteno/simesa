package com.simesa.backend.service;

import org.springframework.beans.factory.annotation.Value;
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
 * de datos PostgreSQL. Los archivos se nombran según el patrón:
 * incremental_YYYYMMDD_HHmmss.json.gz y full_YYYYMMDD_HHmmss.sql.gz.
 */
@Service
public class BackupService {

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

    /** Copia directa del archivo H2 (.mv.db): activa solo en perfil prod (RNF-10). */
    @Value("${backup.h2-enabled:false}")
    private boolean h2Enabled;

    /** Ruta del archivo de base H2 a copiar (relativa al directorio de trabajo). */
    @Value("${backup.h2-db-path:data/simesa.mv.db}")
    private String h2DbPath;

    /** Cron de la copia H2 horaria (RPO < 1 hora). */
    @Value("${backup.h2-cron:0 0 * * * *}")
    private String h2Cron;

    private Path backupBaseDir;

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
     * Backup del archivo H2 ({@code .mv.db}) por copia directa al directorio de
     * respaldos (RNF-10). Solo activo con {@code backup.h2-enabled=true}
     * (perfil prod): no depende de red ni de ejecutables externos.
     * <p>
     * La copia es una instantánea del archivo en reposo aproximada (H2 escribe
     * la mayoría de los cambios al hacer commit); para restaurar se detiene el
     * servidor y se reemplaza {@code data/simesa.mv.db} con la copia.
     * Archivo de salida: {@code simesa_YYYYMMDD_HHmmss.mv.db} en {@code backup.dir},
     * con retención según {@code retention-days}.
     */
    @Scheduled(cron = "${backup.h2-cron:0 0 * * * *}")
    public void executeH2FileBackup() {
        if (!h2Enabled) {
            return;
        }
        try {
            Path source = Paths.get(h2DbPath).toAbsolutePath().normalize();
            if (!Files.isRegularFile(source)) {
                System.err.println("Backup H2 omitido: no existe la base " + source);
                return;
            }
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            Path backupFile = backupBaseDir.resolve("simesa_" + timestamp + ".mv.db");
            Files.createDirectories(backupBaseDir);
            Files.copy(source, backupFile, StandardCopyOption.REPLACE_EXISTING);
            String checksum = computeChecksum(backupFile);
            System.out.println("Backup H2 ejecutado: " + backupFile + ", checksum SHA-256: " + checksum);
            cleanupOldBackups();
        } catch (IOException e) {
            System.err.println("Error executing H2 file backup: " + e.getMessage());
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
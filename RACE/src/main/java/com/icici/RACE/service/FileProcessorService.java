package com.icici.RACE.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

@Service
public class FileProcessorService {

    private static final Logger logger = LoggerFactory.getLogger(FileProcessorService.class);

    @Value("${base.folder}")
    private String BASE_DIR;

    @Value("${client.endpoint-url}")
    private String ENDPOINT_URL;

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;

    public FileProcessorService(ObjectMapper objectMapper, RestTemplate restTemplate) {
        this.objectMapper = objectMapper;
        this.restTemplate = restTemplate;
    }

    public void processFiles() {
        try {
            File mainFolder = new File(BASE_DIR);
            File[] clientFolders = mainFolder.listFiles(File::isDirectory);

            if (clientFolders == null || clientFolders.length == 0) {
                logger.info("No client folders found.");
                return;
            }

            for (File clientFolder : clientFolders) {
                String clientName = clientFolder.getName();
                logger.info("Processing files for client: {}", clientName);

                File inputFolder = new File(clientFolder, "INPUT");
                File outputFolder = new File(clientFolder, "output_files");
                File backupFolder = new File(clientFolder, "backup");

                if (!inputFolder.exists()) inputFolder.mkdirs();
                if (!outputFolder.exists()) outputFolder.mkdirs();
                if (!backupFolder.exists()) backupFolder.mkdirs();

                File[] files = inputFolder.listFiles((dir, name) -> name.endsWith(".txt"));
                if (files == null || files.length == 0) {
                    logger.info("No input files found for client: {}", clientName);
                    continue;
                }

                for (File file : files) {
                    logger.info("Processing file: {} for client: {}", file.getName(), clientName);

                    // Extract account number from the file name (assuming file name format: accountNumber_date.txt)
                    String fileName = file.getName();
                    String accountNumber = fileName.split("_")[0]; // Assuming account number is before the underscore
                    logger.info("Printing account number : "+accountNumber);
                    List<Map<String, String>> jsonData = convertPipeSeparatedFileToJson(file);
                    if (jsonData.isEmpty()) {
                        logger.warn("Skipping empty or invalid file: {}", fileName);
                        continue;
                    }
                    logger.info("JSON Data "+ jsonData);
                    saveJsonFile(fileName, jsonData, outputFolder);

                    sendToEndpoint(jsonData, clientName, accountNumber); // Pass account number in header

                    moveFileToBackup(file, backupFolder);
                }
            }
        } catch (Exception e) {
            logger.error("Error processing files", e);
        }
    }

    private List<Map<String, String>> convertPipeSeparatedFileToJson(File file) {
        List<Map<String, String>> jsonList = new ArrayList<>();
        try {
            List<String> lines = Files.readAllLines(file.toPath());
            if (lines.isEmpty()) {
                logger.warn("File is empty: {}", file.getName());
                return jsonList;
            }

            String[] headers = null;
            int headerLineIndex = -1;

            for (int i = 0; i < lines.size(); i++) {
                String currentLine = lines.get(i).trim();
                if (currentLine.startsWith("ID|")) {
                    headers = currentLine.split("\\|");
                    headerLineIndex = i;
                    logger.info("Found header at line {}: {}", i + 1, Arrays.toString(headers));
                    break;
                }
            }

            if (headers == null) {
                logger.warn("No valid header found in file: {}", file.getName());
                return jsonList;
            }

            for (int i = headerLineIndex + 1; i < lines.size(); i++) {
                String[] values = lines.get(i).split("\\|");
                if (values.length != headers.length) {
                    logger.warn("Skipping malformed line {} in file {}", i + 1, file.getName());
                    continue;
                }
                Map<String, String> jsonObject = new LinkedHashMap<>();
                for (int j = 0; j < headers.length; j++) {
                    jsonObject.put(headers[j].trim(), values[j].trim());
                }
                jsonList.add(jsonObject);
            }
            return jsonList;
        } catch (IOException e) {
            logger.error("Error reading file: {}", file.getName(), e);
            return Collections.emptyList();
        }
    }

    private void saveJsonFile(String originalFileName, List<Map<String, String>> jsonData, File outputFolder) {
        try {
            String jsonFileName = originalFileName.replace(".txt", ".json");
            File outputFile = new File(outputFolder, jsonFileName);

            objectMapper.writerWithDefaultPrettyPrinter().writeValue(outputFile, jsonData);
            logger.info("Saved JSON file: {} in output folder: {}", jsonFileName, outputFolder.getAbsolutePath());
        } catch (IOException e) {
            logger.error("Error saving JSON file: {}", originalFileName, e);
        }
    }

    private void moveFileToBackup(File file, File backupFolder) {
        try {
            File backupFile = new File(backupFolder, file.getName());
            Files.move(file.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            logger.info("Moved file to backup: {}", backupFile.getAbsolutePath());
        } catch (IOException e) {
            logger.error("Error moving file to backup: {}", file.getName(), e);
        }
    }

    private void sendToEndpoint(List<Map<String, String>> jsonData, String clientCode, String accountNumber) {
        try {
            logger.info("Sending data to endpoint: {}", ENDPOINT_URL);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("client-code", clientCode); // existing header for client code
            headers.set("account-number", accountNumber); // new header for account number

            HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(jsonData), headers);

            restTemplate.postForEntity(ENDPOINT_URL, entity, String.class);
            logger.info("Data successfully sent to endpoint with account-number: {}", accountNumber);
        } catch (Exception e) {
            logger.error("Failed to send data to endpoint: {}", e.getMessage());
        }
    }
}


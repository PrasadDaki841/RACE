package com.icici.RACE.scheduler;

import com.icici.RACE.service.FileProcessorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class FileProcessingScheduler {

    private static final Logger logger = LoggerFactory.getLogger(FileProcessingScheduler.class);
    private final FileProcessorService fileProcessorService;

    public FileProcessingScheduler(FileProcessorService fileProcessorService) {
        this.fileProcessorService = fileProcessorService;
    }

    @Scheduled(fixedRate = 60000) // Runs every minute
    public void scheduleFileProcessing() {
        logger.info("Scheduler triggered: Processing files...");
        fileProcessorService.processFiles();
    }
}

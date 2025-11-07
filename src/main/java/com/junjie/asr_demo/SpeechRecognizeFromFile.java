package com.junjie.asr_demo;
import com.microsoft.cognitiveservices.speech.*;
import com.microsoft.cognitiveservices.speech.audio.AudioConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

public class SpeechRecognizeFromFile {

    public void recognize(String audioFilePath,String subscriptionKey, String endpointUrl) throws java.net.URISyntaxException, ExecutionException, InterruptedException {
        // Placeholder for future speech recognition implementation
        SpeechConfig speechConfig = SpeechConfig.fromEndpoint(new java.net.URI(endpointUrl), subscriptionKey);
        speechConfig.enableDictation();
        speechConfig.setProperty(PropertyId.SpeechServiceConnection_InitialSilenceTimeoutMs, "60000");
        speechConfig.setProperty(PropertyId.SpeechServiceConnection_EndSilenceTimeoutMs, "60000");
        speechConfig.setProperty(PropertyId.Speech_SegmentationStrategy, "Semantic");
        AutoDetectSourceLanguageConfig autoDetectSourceLanguageConfig =AutoDetectSourceLanguageConfig.fromLanguages(Arrays.asList("en-US", "de-DE", "zh-CN"));
        speechConfig.setProperty(PropertyId.SpeechServiceConnection_LanguageIdMode, "Continuous");

        recognizedFromFile(audioFilePath,speechConfig,autoDetectSourceLanguageConfig);
    }

    /**
     * Recognizes speech from a file. Supports both regular file paths and classpath resources.
     * If the file path doesn't exist as a regular file, tries to load it from classpath.
     */
    public void recognizedFromFile(String audioFilePath,SpeechConfig speechConfig,AutoDetectSourceLanguageConfig autoDetectSourceLanguageConfig) throws ExecutionException, InterruptedException {
        AudioConfig audioConfig;
        File tempFile = null;
        
        try {
            // First try as regular file path
            File file = new File(audioFilePath);
            if (file.exists()) {
                audioConfig = AudioConfig.fromWavFileInput(audioFilePath);
            } else {
                // Try loading from classpath
                InputStream inputStream = getClass().getClassLoader().getResourceAsStream(audioFilePath);
                if (inputStream == null) {
                    throw new IllegalArgumentException("Audio file not found: " + audioFilePath + " (checked filesystem and classpath)");
                }
                
                // Copy classpath resource to temporary file (required by Azure SDK)
                tempFile = Files.createTempFile("speech-", ".wav").toFile();
                tempFile.deleteOnExit();
                try (FileOutputStream out = new FileOutputStream(tempFile)) {
                    byte[] buffer = new byte[8192];
                    int bytesRead;
                    while ((bytesRead = inputStream.read(buffer)) != -1) {
                        out.write(buffer, 0, bytesRead);
                    }
                }
                inputStream.close();
                audioConfig = AudioConfig.fromWavFileInput(tempFile.getAbsolutePath());
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to load audio file: " + audioFilePath, e);
        }
        
        final File finalTempFile = tempFile;
        SpeechRecognizer speechRecognizer = new SpeechRecognizer(speechConfig,autoDetectSourceLanguageConfig,audioConfig);
        
        final Semaphore doneSemaphone = new Semaphore(0);

        speechRecognizer.recognizing.addEventListener((s, e) -> {
            System.out.println("RECOGNIZING: Text=" + e.getResult().getText());
        });

        speechRecognizer.recognized.addEventListener((s, e) -> {
            AutoDetectSourceLanguageResult autoDetectSourceLanguageResult = AutoDetectSourceLanguageResult.fromResult(e.getResult());
            String language = autoDetectSourceLanguageResult.getLanguage();
            if (e.getResult().getReason() == ResultReason.RecognizedSpeech) {
                System.out.println(" RECOGNIZED: Text = " + e.getResult().getText());
                System.out.println(" RECOGNIZED: Language = " + language);
            }
            else if (e.getResult().getReason() == ResultReason.NoMatch) {
                if (language == null || language.isEmpty() || language.toLowerCase().equals("unknown")) {
                    System.out.println(" NOMATCH: Speech Language could not be detected.");
                }
                else {
                    System.out.println(" NOMATCH: Speech could not be recognized.");
                }
            }
        });

        speechRecognizer.canceled.addEventListener((s, e) -> {
            System.out.println(" CANCELED: Reason = " + e.getReason());
            if (e.getReason() == CancellationReason.Error) {
                System.out.println(" CANCELED: ErrorCode = " + e.getErrorCode());
                System.out.println(" CANCELED: ErrorDetails = " + e.getErrorDetails());
                System.out.println(" CANCELED: Did you update the subscription info?");
            }
            doneSemaphone.release();
        });


        speechRecognizer.sessionStarted.addEventListener((s, e) -> {
            System.out.println("\n Session started event.");
        });

        speechRecognizer.sessionStopped.addEventListener((s, e) -> {
            System.out.println("\n Session stopped event.");
            doneSemaphone.release();
        });

        // Starts continuous recognition and wait for processing to end
        System.out.println(" Recognizing from WAV file... please wait");
        speechRecognizer.startContinuousRecognitionAsync().get();
        doneSemaphone.tryAcquire(30, TimeUnit.SECONDS);

        // Stop continuous recognition
        speechRecognizer.stopContinuousRecognitionAsync().get();

        // Clean up temp file if created
        if (finalTempFile != null && finalTempFile.exists()) {
            finalTempFile.delete();
        }

        autoDetectSourceLanguageConfig.close();
        audioConfig.close();
        speechConfig.close();
        speechRecognizer.close();
        
    }
    
}

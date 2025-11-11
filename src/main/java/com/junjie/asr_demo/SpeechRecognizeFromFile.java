package com.junjie.asr_demo;
import com.microsoft.cognitiveservices.speech.*;
import com.microsoft.cognitiveservices.speech.audio.AudioConfig;
import com.microsoft.cognitiveservices.speech.audio.AudioInputStream;
import com.microsoft.cognitiveservices.speech.audio.AudioStreamFormat;
import com.microsoft.cognitiveservices.speech.audio.PushAudioInputStream;

import java.io.File;
import java.io.FileInputStream;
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

    /**
     * Recognizes speech using a push stream. Reads WAV header to auto-detect format.
     * Simulates real-time streaming by pushing audio data in chunks.
     * 
     * @param audioFilePath Path to audio file (filesystem or classpath)
     * @param subscriptionKey Azure Speech subscription key
     * @param endpointUrl Azure Speech endpoint URL
     * @param languageCode Specific language code (e.g., "zh-CN", "en-US", "de-DE")
     * @throws Exception if recognition fails
     */
    public void recognizeWithPushStream(String audioFilePath, String subscriptionKey, String endpointUrl) throws Exception {
        // Load audio file first to read header
        InputStream audioStream = loadAudioStream(audioFilePath);
        
        // Read WAV header to get actual audio format
        WavFormat wavFormat = readWavHeader(audioStream);
        System.out.println("Detected WAV format: " + wavFormat.sampleRate + "Hz, " + 
                          wavFormat.bitsPerSample + "-bit, " + wavFormat.channels + " channel(s)");

        // Create push stream with detected format
        AudioStreamFormat audioFormat = AudioStreamFormat.getWaveFormatPCM(
            wavFormat.sampleRate, wavFormat.bitsPerSample, wavFormat.channels);
        PushAudioInputStream pushStream = AudioInputStream.createPushStream(audioFormat);

        // Create speech config with specific language
        SpeechConfig speechConfig = SpeechConfig.fromEndpoint(new java.net.URI(endpointUrl), subscriptionKey);
        //speechConfig.setSpeechRecognitionLanguage(languageCode);
        speechConfig.enableDictation();
        speechConfig.setProperty(PropertyId.SpeechServiceConnection_InitialSilenceTimeoutMs, "60000");
        speechConfig.setProperty(PropertyId.SpeechServiceConnection_EndSilenceTimeoutMs, "60000");
        speechConfig.setProperty(PropertyId.Speech_SegmentationStrategy, "Semantic");
        AutoDetectSourceLanguageConfig autoDetectSourceLanguageConfig =AutoDetectSourceLanguageConfig.fromLanguages(Arrays.asList("en-US", "de-DE", "zh-CN"));

        // Create audio config from push stream
        AudioConfig audioConfig = AudioConfig.fromStreamInput(pushStream);
        SpeechRecognizer recognizer = new SpeechRecognizer(speechConfig,autoDetectSourceLanguageConfig,audioConfig);

        final Semaphore stopSemaphore = new Semaphore(0);

        // Event handlers
        recognizer.recognizing.addEventListener((s, e) -> {
            System.out.println("RECOGNIZING (partial): Text=" + e.getResult().getText());
        });

        recognizer.recognized.addEventListener((s, e) -> {
            if (e.getResult().getReason() == ResultReason.RecognizedSpeech) {
                // Extract detected language from result
                AutoDetectSourceLanguageResult langResult = AutoDetectSourceLanguageResult.fromResult(e.getResult());
                String detectedLanguage = langResult.getLanguage();
                
                System.out.println("RECOGNIZED: Text=" + e.getResult().getText());
                System.out.println("DETECTED LANGUAGE: " + detectedLanguage);
            } else if (e.getResult().getReason() == ResultReason.NoMatch) {
                System.out.println("NOMATCH: Speech could not be recognized.");
            }
        });

        recognizer.canceled.addEventListener((s, e) -> {
            System.out.println("CANCELED: Reason=" + e.getReason());
            if (e.getReason() == CancellationReason.Error) {
                System.out.println("CANCELED: ErrorCode=" + e.getErrorCode());
                System.out.println("CANCELED: ErrorDetails=" + e.getErrorDetails());
            }
            stopSemaphore.release();
        });

        recognizer.sessionStarted.addEventListener((s, e) -> {
            System.out.println("\nSession started (push stream mode)");
        });

        recognizer.sessionStopped.addEventListener((s, e) -> {
            System.out.println("\nSession stopped");
            stopSemaphore.release();
        });

        // Start continuous recognition
        System.out.println("Starting push stream recognition...");
        recognizer.startContinuousRecognitionAsync().get();

        // Push audio data in chunks (audioStream already loaded and header skipped)
        try {
            // Calculate chunk size based on sample rate (100ms of audio)
            int chunkSize = (int)(wavFormat.sampleRate * wavFormat.channels * (wavFormat.bitsPerSample / 8) * 0.1);
            byte[] buffer = new byte[chunkSize];
            int bytesRead;
            
            System.out.println("Pushing audio data in chunks (simulating real-time stream)...");
            while ((bytesRead = audioStream.read(buffer)) != -1) {
                if (bytesRead == buffer.length) {
                    pushStream.write(buffer);
                } else {
                    // Last chunk might be smaller
                    pushStream.write(Arrays.copyOfRange(buffer, 0, bytesRead));
                }
                
                // Simulate real-time streaming delay (optional)
                // Thread.sleep(100); // Uncomment to simulate 100ms intervals
            }
            
            // Signal end of audio stream
            pushStream.close();
            System.out.println("Finished pushing audio data. Waiting for recognition to complete...");
            
        } finally {
            audioStream.close();
        }

        // Wait for recognition to complete (with timeout)
        stopSemaphore.tryAcquire(60, TimeUnit.SECONDS);

        // Stop recognition
        recognizer.stopContinuousRecognitionAsync().get();

        // Cleanup
        audioConfig.close();
        speechConfig.close();
        recognizer.close();
        
        System.out.println("Push stream recognition completed.");
    }

    /**
     * Helper method to load audio stream from file path or classpath.
     */
    private InputStream loadAudioStream(String audioFilePath) throws Exception {
        File file = new File(audioFilePath);
        if (file.exists()) {
            return new FileInputStream(file);
        } else {
            // Try loading from classpath
            InputStream stream = getClass().getClassLoader().getResourceAsStream(audioFilePath);
            if (stream == null) {
                throw new IllegalArgumentException("Audio file not found: " + audioFilePath);
            }
            return stream;
        }
    }

    /**
     * Reads WAV file header to extract audio format information.
     * Skips the header data, leaving the stream positioned at the start of audio data.
     */
    private WavFormat readWavHeader(InputStream stream) throws Exception {
        byte[] header = new byte[44]; // Standard WAV header is 44 bytes
        int bytesRead = stream.read(header);
        
        if (bytesRead < 44) {
            throw new IllegalArgumentException("Invalid WAV file: header too short");
        }

        // Verify RIFF header
        String riff = new String(header, 0, 4);
        if (!"RIFF".equals(riff)) {
            throw new IllegalArgumentException("Invalid WAV file: missing RIFF header");
        }

        // Verify WAVE format
        String wave = new String(header, 8, 4);
        if (!"WAVE".equals(wave)) {
            throw new IllegalArgumentException("Invalid WAV file: missing WAVE format");
        }

        // Extract format information (little-endian)
        int channels = (header[22] & 0xFF) | ((header[23] & 0xFF) << 8);
        int sampleRate = (header[24] & 0xFF) | ((header[25] & 0xFF) << 8) | 
                        ((header[26] & 0xFF) << 16) | ((header[27] & 0xFF) << 24);
        int bitsPerSample = (header[34] & 0xFF) | ((header[35] & 0xFF) << 8);

        return new WavFormat(sampleRate, (short)bitsPerSample, (short)channels);
    }

    /**
     * Simple class to hold WAV format information.
     */
    private static class WavFormat {
        final long sampleRate;
        final short bitsPerSample;
        final short channels;

        WavFormat(long sampleRate, short bitsPerSample, short channels) {
            this.sampleRate = sampleRate;
            this.bitsPerSample = bitsPerSample;
            this.channels = channels;
        }
    }
    
}

package com.junjie.asr_demo;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import java.net.URISyntaxException;

@RestController
public class AsrController {
    @GetMapping("/transcribe")
    public String transcribe() throws URISyntaxException, InterruptedException, java.util.concurrent.ExecutionException {
        SpeechRecognizeFromFile speechRecognizeFromFile = new SpeechRecognizeFromFile();
        // TODO: Externalize sensitive values (application.properties or environment variables)
        String subscriptionKey = "xxx";
        String endpointUrl = "https://southeastasia.api.cognitive.microsoft.com/";
        String wavPath = "long1.wav"; // Loads from src/main/resources/ when packaged as JAR
        speechRecognizeFromFile.recognize(wavPath,subscriptionKey, endpointUrl);

        return "success";

    }

    @GetMapping("/transcribe-push")
    public String transcribePushStream() throws Exception {
        SpeechRecognizeFromFile speechRecognizeFromFile = new SpeechRecognizeFromFile();
        // TODO: Externalize sensitive values (application.properties or environment variables)
        String subscriptionKey = "xxx";
        String endpointUrl = "https://southeastasia.api.cognitive.microsoft.com/";
        String wavPath = "longlong.wav"; // Loads from src/main/resources/ when packaged as JAR
        //String languageCode = "zh-CN"; // Specific language: zh-CN, en-US, de-DE, etc.
        
        // Use push stream with 8kHz 16-bit PCM and specific language
        speechRecognizeFromFile.recognizeWithPushStream(wavPath, subscriptionKey, endpointUrl);

        return "Push stream recognition completed successfully";
    }

}

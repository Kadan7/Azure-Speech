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
        String subscriptionKey = "xxxxxxx";
        String endpointUrl = "https://southeastasia.api.cognitive.microsoft.com/";
        String wavPath = "/Users/lijunjie/downloads/long1.wav"; // TODO: make dynamic (query param or upload)
        speechRecognizeFromFile.recognize(wavPath,subscriptionKey, endpointUrl);

        return "success";

    }

}

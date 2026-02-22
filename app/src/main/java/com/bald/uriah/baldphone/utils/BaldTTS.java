/*
 * Copyright 2025 BaldPhone Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bald.uriah.baldphone.utils;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.util.Log;

import java.util.Locale;

import android.media.AudioAttributes;
import android.media.AudioManager;

public class BaldTTS {
    private static final String TAG = "BaldTTS";
    private static BaldTTS instance;
    private TextToSpeech tts;
    private boolean isInitialized = false;
    private Context context;

    private BaldTTS(Context context) {
        this.context = context;
        Log.d(TAG, "Initializing TTS...");
        tts = new TextToSpeech(context.getApplicationContext(), status -> {
            if (status == TextToSpeech.SUCCESS) {
                // Set Audio Attributes
                AudioAttributes audioAttributes = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build();
                tts.setAudioAttributes(audioAttributes);

                int result = tts.setLanguage(Locale.getDefault());
                Log.d(TAG, "TTS Language set result: " + result + ", Locale: " + Locale.getDefault());
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.e(TAG, "Language not supported");
                } else {
                    isInitialized = true;
                    Log.d(TAG, "TTS Initialized successfully");
                }
            } else {
                Log.e(TAG, "Initialization failed with status: " + status);
            }
        });
    }

    public static synchronized BaldTTS getInstance(Context context) {
        if (instance == null) {
            instance = new BaldTTS(context);
        }
        return instance;
    }

    public void speak(CharSequence text) {
        Log.d(TAG, "Request to speak: " + text);
        
        // Check Volume
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        int currentVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        int maxVolume = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        Log.d(TAG, "Current Music Volume: " + currentVolume + "/" + maxVolume);

        if (isInitialized && text != null) {
            int result = tts.speak(text.toString(), TextToSpeech.QUEUE_FLUSH, null, null);
            Log.d(TAG, "tts.speak result: " + result);
        } else {
            Log.e(TAG, "Cannot speak. Initialized: " + isInitialized + ", Text: " + text);
        }
    }
    
    public void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
    }
}

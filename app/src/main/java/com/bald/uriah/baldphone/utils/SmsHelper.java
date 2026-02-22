/*
 * Copyright 2019 Uriah Shaul Mandel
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

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.os.Build;
import android.provider.ContactsContract;
import android.telephony.SmsManager;
import android.util.Log;

import com.bald.uriah.baldphone.activities.SOSActivity;
import com.bald.uriah.baldphone.databases.contacts.MiniContact;

import java.util.ArrayList;
import java.util.List;

/**
 * Helper class for sending SMS messages to emergency contacts.
 */
public class SmsHelper {
    private static final String TAG = "SmsHelper";

    /**
     * Result of SMS sending operation
     */
    public static class SmsResult {
        public final int successCount;
        public final int failCount;
        public final List<String> failedContacts;

        public SmsResult(int successCount, int failCount, List<String> failedContacts) {
            this.successCount = successCount;
            this.failCount = failCount;
            this.failedContacts = failedContacts;
        }
    }

    /**
     * Send SMS to all emergency contacts
     * @param context Context
     * @param message Message to send
     * @return Result of the operation
     */
    public static SmsResult sendToEmergencyContacts(Context context, String message) {
        List<MiniContact> contacts = SOSActivity.PinHelper.getAllPinnedContacts(context);

        if (contacts == null || contacts.isEmpty()) {
            Log.w(TAG, "No emergency contacts configured");
            return new SmsResult(0, 0, new ArrayList<>());
        }

        SmsManager smsManager;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            smsManager = context.getSystemService(SmsManager.class);
        } else {
            smsManager = SmsManager.getDefault();
        }

        int successCount = 0;
        int failCount = 0;
        List<String> failedContacts = new ArrayList<>();

        for (MiniContact contact : contacts) {
            String phoneNumber = getPhoneNumber(context, contact.id);
            if (phoneNumber != null && !phoneNumber.isEmpty()) {
                try {
                    smsManager.sendTextMessage(phoneNumber, null, message, null, null);
                    successCount++;
                    Log.i(TAG, "SMS sent to: " + contact.name + " (" + phoneNumber + ")");
                } catch (Exception e) {
                    failCount++;
                    failedContacts.add(contact.name != null ? contact.name : phoneNumber);
                    Log.e(TAG, "Failed to send SMS to " + contact.name + ": " + e.getMessage());
                }
            } else {
                failCount++;
                failedContacts.add(contact.name != null ? contact.name : "Unknown");
                Log.w(TAG, "No phone number found for contact: " + contact.name);
            }
        }

        return new SmsResult(successCount, failCount, failedContacts);
    }

    /**
     * Get phone number for a contact by ID
     * @param context Context
     * @param contactId Contact ID
     * @return Phone number or null if not found
     */
    public static String getPhoneNumber(Context context, int contactId) {
        ContentResolver contentResolver = context.getContentResolver();

        // Query phone numbers for this contact
        try (Cursor cursor = contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?",
                new String[]{String.valueOf(contactId)},
                ContactsContract.CommonDataKinds.Phone.IS_PRIMARY + " DESC")) {

            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(cursor.getColumnIndex(
                        ContactsContract.CommonDataKinds.Phone.NUMBER));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting phone number for contact " + contactId, e);
        }

        return null;
    }

    /**
     * Get all phone numbers for a contact by ID
     * @param context Context
     * @param contactId Contact ID
     * @return List of phone numbers
     */
    public static List<String> getAllPhoneNumbers(Context context, int contactId) {
        List<String> phoneNumbers = new ArrayList<>();
        ContentResolver contentResolver = context.getContentResolver();

        try (Cursor cursor = contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?",
                new String[]{String.valueOf(contactId)},
                null)) {

            if (cursor != null) {
                while (cursor.moveToNext()) {
                    String number = cursor.getString(cursor.getColumnIndex(
                            ContactsContract.CommonDataKinds.Phone.NUMBER));
                    if (number != null && !number.isEmpty()) {
                        phoneNumbers.add(number);
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting phone numbers for contact " + contactId, e);
        }

        return phoneNumbers;
    }

    /**
     * Format phone number for display (remove spaces, dashes, etc.)
     */
    public static String formatPhoneNumber(String phoneNumber) {
        if (phoneNumber == null) return null;
        return phoneNumber.replaceAll("[\\s\\-\\(\\)]", "");
    }
}

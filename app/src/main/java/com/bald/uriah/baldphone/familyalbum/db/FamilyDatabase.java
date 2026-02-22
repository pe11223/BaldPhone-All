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

package com.bald.uriah.baldphone.familyalbum.db;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.bald.uriah.baldphone.familyalbum.model.Family;

/**
 * Room database for family album feature.
 */
@Database(entities = {Family.class}, version = 1, exportSchema = false)
public abstract class FamilyDatabase extends RoomDatabase {
    private static final Object LOCK = new Object();
    private static FamilyDatabase familyDatabase = null;

    public static FamilyDatabase getInstance(Context context) {
        synchronized (LOCK) {
            if (familyDatabase == null) {
                familyDatabase = Room.databaseBuilder(
                        context.getApplicationContext(),
                        FamilyDatabase.class,
                        "family_album"
                ).allowMainThreadQueries().build();
            }
            return familyDatabase;
        }
    }

    public abstract FamilyDao familyDao();
}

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

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.bald.uriah.baldphone.familyalbum.model.Family;

import java.util.List;

/**
 * Data Access Object for Family entity.
 */
@Dao
public interface FamilyDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Family family);

    @Update
    void update(Family family);

    @Delete
    void delete(Family family);

    @Query("SELECT * FROM families WHERE familyId = :familyId")
    Family getById(String familyId);

    @Query("SELECT * FROM families ORDER BY createdAt DESC")
    List<Family> getAllFamilies();

    @Query("SELECT * FROM families WHERE isDefault = 1 LIMIT 1")
    Family getDefaultFamily();

    @Query("SELECT COUNT(*) FROM families")
    int getCount();

    @Query("DELETE FROM families WHERE familyId = :familyId")
    void deleteById(String familyId);

    @Query("UPDATE families SET isDefault = 0")
    void clearDefaultFlag();

    @Query("UPDATE families SET isDefault = 1 WHERE familyId = :familyId")
    void setDefault(String familyId);
}

package com.davidkirsch.snapreturn.data.repository

import android.net.Uri

/**
 * Repository interface for Firebase Storage operations.
 */
interface StorageRepository {
    /**
     * Uploads a local file to Firebase Storage.
     * 
     * @param localUri The local Uri of the image file.
     * @param fileName The name to save the file as in storage.
     * @return Result containing the download URL String or an exception.
     */
    suspend fun uploadReceiptImage(localUri: Uri, fileName: String): Result<String>

    /**
     * Uploads a bug report image to Firebase Storage.
     * 
     * @param localUri The local Uri of the image file.
     * @return Result containing the download URL String or an exception.
     */
    suspend fun uploadBugReportImage(localUri: Uri): Result<String>

    /**
     * Uploads a profile photo to Firebase Storage.
     * 
     * @param localUri The local Uri of the image file.
     * @return Result containing the download URL String or an exception.
     */
    suspend fun uploadProfilePhoto(localUri: Uri): Result<String>

    /**
     * Deletes the user's profile photo from Firebase Storage.
     */
    suspend fun deleteProfilePhoto(): Result<Unit>

    /**
     * Retrieves the download URL of the user's profile photo from Firebase Storage if it exists.
     */
    suspend fun getProfilePhotoDownloadUrl(): Result<String>

    /**
     * Deletes an image from Firebase Storage.
     * 
     * @param storageUrl The full download URL or storage path of the image.
     */
    suspend fun deleteImage(storageUrl: String): Result<Unit>

    /**
     * Deletes all images belonging to the current user.
     */
    suspend fun deleteAllUserImages(): Result<Unit>
}

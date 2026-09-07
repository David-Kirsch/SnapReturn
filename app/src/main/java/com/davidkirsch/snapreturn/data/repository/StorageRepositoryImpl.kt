package com.davidkirsch.snapreturn.data.repository

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StorageRepositoryImpl @Inject constructor(
    private val storage: FirebaseStorage,
    private val auth: FirebaseAuth
) : StorageRepository {

    private val userId: String?
        get() = auth.currentUser?.uid

    override suspend fun uploadReceiptImage(localUri: Uri, fileName: String): Result<String> {
        return try {
            val uid = userId ?: return Result.failure(IllegalStateException("User not authenticated"))
            
            // Path: receipt_images/{userId}/{fileName}.jpg
            val storageRef = storage.reference
                .child("receipt_images")
                .child(uid)
                .child("${fileName}.jpg")

            // Upload the file
            storageRef.putFile(localUri).await()

            // Retrieve and return the download URL
            val downloadUrl = storageRef.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun uploadBugReportImage(localUri: Uri): Result<String> {
        return try {
            val uid = userId ?: "anonymous"
            val fileName = "bug_${System.currentTimeMillis()}"
            val storageRef = storage.reference
                .child("bug_reports")
                .child(uid)
                .child("${fileName}.jpg")

            storageRef.putFile(localUri).await()
            val downloadUrl = storageRef.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun uploadProfilePhoto(localUri: Uri): Result<String> {
        return try {
            val uid = userId ?: return Result.failure(IllegalStateException("User not authenticated"))
            val storageRef = storage.reference
                .child("profile_photos")
                .child("$uid.jpg")

            storageRef.putFile(localUri).await()
            val downloadUrl = storageRef.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteProfilePhoto(): Result<Unit> {
        return try {
            val uid = userId ?: return Result.failure(IllegalStateException("User not authenticated"))
            val storageRef = storage.reference
                .child("profile_photos")
                .child("$uid.jpg")
            storageRef.delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getProfilePhotoDownloadUrl(): Result<String> {
        return try {
            val uid = userId ?: return Result.failure(IllegalStateException("User not authenticated"))
            val storageRef = storage.reference
                .child("profile_photos")
                .child("$uid.jpg")
            val downloadUrl = storageRef.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteImage(storageUrl: String): Result<Unit> {
        return try {
            // Firebase Storage can delete directly from a URL
            val storageRef = storage.getReferenceFromUrl(storageUrl)
            storageRef.delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            // Log error but might not want to fail if it's already gone
            Result.failure(e)
        }
    }

    override suspend fun deleteAllUserImages(): Result<Unit> {
        return try {
            val uid = userId ?: return Result.failure(IllegalStateException("User not authenticated"))
            val userFolderRef = storage.reference.child("receipt_images").child(uid)
            
            // List all files in the user's folder and delete them
            val listResult = userFolderRef.listAll().await()
            for (fileRef in listResult.items) {
                fileRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private val moshi by lazy {
        com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
    }

    override suspend fun fetchAppConfig(configPath: String): Result<com.davidkirsch.snapreturn.data.model.AppConfig> {
        return try {
            val maxBytes: Long = 1024 * 1024 // 1 MB limit
            val bytes = try {
                storage.reference.child(configPath).getBytes(maxBytes).await()
            } catch (e: Exception) {
                if (configPath != "app_config.json") {
                    storage.reference.child("app_config.json").getBytes(maxBytes).await()
                } else {
                    throw e
                }
            }

            val jsonString = String(bytes, Charsets.UTF_8)
            val adapter = moshi.adapter(com.davidkirsch.snapreturn.data.model.AppConfig::class.java)
            val config = adapter.fromJson(jsonString)
            if (config != null) {
                Result.success(config)
            } else {
                Result.failure(IllegalStateException("Failed to parse AppConfig from remote JSON"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

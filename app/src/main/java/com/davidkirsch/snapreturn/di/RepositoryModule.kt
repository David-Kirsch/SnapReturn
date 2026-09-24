package com.davidkirsch.snapreturn.di

import com.davidkirsch.snapreturn.data.repository.AuthRepository
import com.davidkirsch.snapreturn.data.repository.AuthRepositoryImpl
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.data.repository.BillingRepositoryImpl
import com.davidkirsch.snapreturn.data.repository.FeedbackRepository
import com.davidkirsch.snapreturn.data.repository.FeedbackRepositoryImpl
import com.davidkirsch.snapreturn.data.repository.FirestoreRepository
import com.davidkirsch.snapreturn.data.repository.FirestoreRepositoryImpl
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.data.repository.ReceiptRepositoryImpl
import com.davidkirsch.snapreturn.data.repository.StorageRepository
import com.davidkirsch.snapreturn.data.repository.StorageRepositoryImpl
import com.davidkirsch.snapreturn.data.repository.SupportChatRepository
import com.davidkirsch.snapreturn.data.repository.SupportChatRepositoryImpl
import com.davidkirsch.snapreturn.data.repository.WishlistRepository
import com.davidkirsch.snapreturn.data.repository.WishlistRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindReceiptRepository(
        receiptRepositoryImpl: ReceiptRepositoryImpl
    ): ReceiptRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        authRepositoryImpl: AuthRepositoryImpl
    ): AuthRepository

    @Binds
    @Singleton
    abstract fun bindFirestoreRepository(
        firestoreRepositoryImpl: FirestoreRepositoryImpl
    ): FirestoreRepository

    @Binds
    @Singleton
    abstract fun bindStorageRepository(
        storageRepositoryImpl: StorageRepositoryImpl
    ): StorageRepository

    @Binds
    @Singleton
    abstract fun bindBillingRepository(
        billingRepositoryImpl: BillingRepositoryImpl
    ): BillingRepository

    @Binds
    @Singleton
    abstract fun bindFeedbackRepository(
        feedbackRepositoryImpl: FeedbackRepositoryImpl
    ): FeedbackRepository

    @Binds
    @Singleton
    abstract fun bindWishlistRepository(
        wishlistRepositoryImpl: WishlistRepositoryImpl
    ): WishlistRepository

    @Binds
    @Singleton
    abstract fun bindSupportChatRepository(
        supportChatRepositoryImpl: SupportChatRepositoryImpl
    ): SupportChatRepository
}

package com.example.di

import android.content.Context
import com.example.data.local.LocalAccountStorage
import com.example.data.mock.MockAdminRepository
import com.example.data.mock.MockAuthRepository
import com.example.data.mock.MockCatalogRepository
import com.example.data.mock.MockCustomerRepository
import com.example.data.mock.MockDocumentRepository
import com.example.data.mock.MockStoreRepository
import com.example.data.mock.MockSubscriptionRepository
import com.example.data.mock.PendingOnlineVerificationService
import com.example.data.mock.PendingPdfExportService
import com.example.data.mock.WorkspaceCoordinator
import com.example.data.remote.BluPayPaymentGatewayService
import com.example.data.remote.CloudAccountService
import com.example.data.remote.XingchiGptQuoteService
import com.example.domain.repository.AdminRepository
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.CatalogRepository
import com.example.domain.repository.CustomerRepository
import com.example.domain.repository.DocumentRepository
import com.example.domain.repository.OnlineVerificationLinkService
import com.example.domain.repository.PaymentGatewayService
import com.example.domain.repository.PdfExportService
import com.example.domain.repository.StoreRepository
import com.example.domain.repository.SubscriptionRepository

/**
 * کانتینر مرکزی وابستگی‌های QuotePro با پشتیبانی ذخیره‌سازی محلی و همگام‌سازی ابری با وب‌سایت.
 */
object QuoteProContainer {
    private var coordinatorInstance: WorkspaceCoordinator? = null
    private val cloudAccountService by lazy { CloudAccountService() }

    @Synchronized
    fun init(context: Context) {
        if (coordinatorInstance == null) {
            coordinatorInstance = WorkspaceCoordinator(
                storage = LocalAccountStorage(context.applicationContext),
                cloudService = cloudAccountService
            )
        }
    }

    private val coordinator: WorkspaceCoordinator
        get() = coordinatorInstance ?: WorkspaceCoordinator(cloudService = cloudAccountService).also {
            coordinatorInstance = it
        }

    val authRepository: AuthRepository by lazy { MockAuthRepository(coordinator) }
    val storeRepository: StoreRepository by lazy { MockStoreRepository(coordinator) }
    val customerRepository: CustomerRepository by lazy { MockCustomerRepository(coordinator) }
    val catalogRepository: CatalogRepository by lazy { MockCatalogRepository(coordinator) }
    val documentRepository: DocumentRepository by lazy { MockDocumentRepository(coordinator) }
    val subscriptionRepository: SubscriptionRepository by lazy { MockSubscriptionRepository(coordinator) }
    val adminRepository: AdminRepository by lazy { MockAdminRepository(coordinator) }

    val pdfExportService: PdfExportService by lazy { PendingPdfExportService() }
    val onlineVerificationLinkService: OnlineVerificationLinkService by lazy { PendingOnlineVerificationService() }
    val paymentGatewayService: PaymentGatewayService by lazy {
        BluPayPaymentGatewayService(coordinator, cloudAccountService)
    }
    val xingchiGptQuoteService: XingchiGptQuoteService by lazy { XingchiGptQuoteService() }
}

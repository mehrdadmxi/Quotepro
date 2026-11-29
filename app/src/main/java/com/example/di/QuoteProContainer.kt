package com.example.di

import com.example.data.mock.MockAuthRepository
import com.example.data.mock.MockCatalogRepository
import com.example.data.mock.MockCustomerRepository
import com.example.data.mock.MockDocumentRepository
import com.example.data.mock.MockStoreRepository
import com.example.data.mock.MockSubscriptionRepository
import com.example.data.mock.PendingOnlineVerificationService
import com.example.data.mock.PendingPaymentGatewayService
import com.example.data.mock.PendingPdfExportService
import com.example.data.remote.XingchiGptQuoteService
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
 * کانتینر مرکزی وابستگی‌های QuotePro.
 * طراحی شده به صورت ماژولار تا در آینده به سادگی با Hilt و پیاده‌سازی‌های Firebase جایگزین شود.
 */
object QuoteProContainer {
    val authRepository: AuthRepository by lazy { MockAuthRepository() }
    val storeRepository: StoreRepository by lazy { MockStoreRepository() }
    val customerRepository: CustomerRepository by lazy { MockCustomerRepository() }
    val catalogRepository: CatalogRepository by lazy { MockCatalogRepository() }
    val documentRepository: DocumentRepository by lazy { MockDocumentRepository() }
    val subscriptionRepository: SubscriptionRepository by lazy { MockSubscriptionRepository() }

    val pdfExportService: PdfExportService by lazy { PendingPdfExportService() }
    val onlineVerificationLinkService: OnlineVerificationLinkService by lazy { PendingOnlineVerificationService() }
    val paymentGatewayService: PaymentGatewayService by lazy { PendingPaymentGatewayService() }
    val xingchiGptQuoteService: XingchiGptQuoteService by lazy { XingchiGptQuoteService() }
}

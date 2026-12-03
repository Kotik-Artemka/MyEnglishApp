package com.lito.brief

import android.app.Application
import com.lito.brief.core.dictionary.OfflineDictionary
import com.lito.brief.core.network.BriefApi
import com.lito.brief.core.network.EndpointDiscovery
import com.lito.brief.core.network.SessionStore
import com.lito.brief.core.storage.BriefDatabase
import com.lito.brief.feature.articles.ArticleRepository

class BriefApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(app: Application) {
    val database: BriefDatabase = BriefDatabase.get(app)
    val dictionary: OfflineDictionary = OfflineDictionary.get(app)
    val endpoints: EndpointDiscovery = EndpointDiscovery(app)
    val session: SessionStore = SessionStore(app)
    val api: BriefApi = BriefApi(endpoints, session)
    val articles: ArticleRepository = ArticleRepository(api, endpoints, database, dictionary, session)
}

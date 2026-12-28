package com.example

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class ExampleProvider : MainAPI() {
    override var mainUrl              = "https://hdfilmcehennemi.is"
    override var name                 = "HDFilmCehennemi"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = true
    override val supportedTypes       = setOf(TvType.Movie, TvType.TvSeries)

    override val mainPage = mainPageOf(
        "${mainUrl}/tur/aksiyon-filmleri-izle/"     to "Aksiyon",
        "${mainUrl}/tur/bilim-kurgu-filmleri-izle/" to "Bilim Kurgu",
        "${mainUrl}/tur/korku-filmleri-izle/"       to "Korku",
        "${mainUrl}/tur/komedi-filmleri-izle/"      to "Komedi",
        "${mainUrl}/yabancidiziizle-2/"             to "Yabancı Diziler"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url      = if (page == 1) request.data else "${request.data}page/$page/"
        val document = app.get(url).document
        val home     = document.select("div.poster, article.poster, div.movie-item, div.item").mapNotNull {
            it.toSearchResult()
        }
        return newHomePageResponse(request.name, home)
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val title     = this.selectFirst("h2, h3, .title, a")?.attr("title")?.takeIf { it.isNotBlank() }
            ?: this.selectFirst("h2, h3, .title, span")?.text()?.trim() ?: return null
        val href      = fixUrlNull(this.selectFirst("a")?.attr("href")) ?: return null
        val posterUrl = fixUrlNull(
            this.selectFirst("img")?.attr("data-src")?.takeIf { it.isNotBlank() }
                ?: this.selectFirst("img")?.attr("src")
        )

        return newMovieSearchResponse(title, href, TvType.Movie) {
            this.posterUrl = posterUrl
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = app.get("${mainUrl}/?s=${query}").document
        return document.select("div.poster, article.poster, div.movie-item, div.item").mapNotNull {
            it.toSearchResult()
        }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url).document
        val title    = document.selectFirst("h1")?.text()?.trim() ?: return null
        val poster   = fixUrlNull(
            document.selectFirst("meta[property=og:image]")?.attr("content")
                ?: document.selectFirst("div.poster img, img.poster")?.attr("src")
        )
        val plot     = document.selectFirst("div.description, article p, meta[name=description]")?.text()?.trim()
            ?: document.selectFirst("meta[name=description]")?.attr("content")

        val episodes = document.select("div.seasons a, div.episodes a, ul.episodes li a").mapNotNull { ep ->
            val epHref = fixUrlNull(ep.attr("href")) ?: return@mapNotNull null
            val epName = ep.text().trim()
            newEpisode(epHref) {
                this.name = epName
            }
        }

        return if (episodes.isNotEmpty()) {
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
                this.posterUrl = poster
                this.plot      = plot
            }
        } else {
            newMovieLoadResponse(title, url, TvType.Movie, url) {
                this.posterUrl = poster
                this.plot      = plot
            }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val document = app.get(data).document
        document.select("iframe").forEach { iframe ->
            val src = fixUrlNull(iframe.attr("data-src").takeIf { it.isNotBlank() } ?: iframe.attr("src"))
            if (!src.isNullOrBlank()) {
                loadExtractor(src, data, subtitleCallback, callback)
            }
        }
        return true
    }
}

package com.partfinder.app.data.remote

import com.partfinder.app.data.remote.dto.ReplacementRequestDto
import com.partfinder.app.data.remote.dto.SearchRequestDto
import com.partfinder.app.data.remote.dto.SearchResponseDto
import com.partfinder.app.domain.model.Component
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Retrofit contract talking strictly to your own /backend proxy.
 * DigiKey OAuth2 tokens and Mouser API keys stay server-side in /backend.
 */
interface PartProxyApi {

    @POST("api/search")
    suspend fun searchParts(@Body request: SearchRequestDto): SearchResponseDto

    @GET("api/part/{mpn}")
    suspend fun getPartByMpn(@Path("mpn") mpn: String): Component

    @POST("api/replacements")
    suspend fun findReplacements(@Body request: ReplacementRequestDto): SearchResponseDto
}

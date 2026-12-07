package ir.ganjineh.app.core.network

import ir.ganjineh.app.core.model.PropertySearchFilter
import javax.inject.Inject
import javax.inject.Singleton

interface AiSearchDataSource {
    suspend fun interpretQuery(
        query: String,
        currentFilters: PropertySearchFilter?,
        history: List<AiConversationTurnDto>,
        isRefine: Boolean,
    ): Result<AiInterpretationDto>

    suspend fun explainProperties(
        propertyIds: List<String>,
        query: String?,
    ): Result<AiExplainResponseDto>
}

@Singleton
class RetrofitAiDataSource @Inject constructor(
    private val apiService: GanjinehApiService,
) : AiSearchDataSource {

    override suspend fun interpretQuery(
        query: String,
        currentFilters: PropertySearchFilter?,
        history: List<AiConversationTurnDto>,
        isRefine: Boolean,
    ): Result<AiInterpretationDto> = runCatching {
        val request = AiInterpretRequestDto(
            query = query,
            currentFilters = currentFilters?.toAiDto(),
            history = history.takeLast(6).takeIf { it.isNotEmpty() },
        )
        val response = if (isRefine) {
            apiService.refineQuery(request)
        } else {
            apiService.interpretQuery(request)
        }
        if (!response.ok || response.data == null) {
            throw IllegalStateException(
                response.error?.message ?: "سرویس جستجوی هوشمند در دسترس نیست",
            )
        }
        response.data
    }

    override suspend fun explainProperties(
        propertyIds: List<String>,
        query: String?,
    ): Result<AiExplainResponseDto> = runCatching {
        val response = apiService.explainProperties(
            AiExplainRequestDto(query = query, propertyIds = propertyIds.take(5)),
        )
        if (!response.ok || response.data == null) {
            throw IllegalStateException(
                response.error?.message ?: "خطا در دریافت توضیح هوشمند",
            )
        }
        response.data
    }
}

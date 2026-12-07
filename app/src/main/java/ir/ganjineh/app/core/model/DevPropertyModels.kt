package ir.ganjineh.app.core.model

import androidx.compose.runtime.Immutable

/**
 * Phase 2 UI-only development models and fixtures derived from Stitch HTML exports.
 * Clearly separated from Phase 3/4 production Room entities and API DTOs.
 */
@Immutable
data class PropertyPreviewUiModel(
    val id: String,
    val title: String,
    val neighborhood: String,
    val category: String,
    val transactionType: String,
    val priceToman: Long,
    val areaSqm: Int,
    val bedrooms: Int,
    val relativeDate: String,
    val imageUrl: String,
    val isFavorite: Boolean = false,
    val isComparable: Boolean = false,
    val shortPriceLabel: String = "",
    val locationPrecisionLabel: String = "مکان دقیق",
    val isApproximateLocation: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    val hasCoordinates: Boolean get() = latitude != null && longitude != null
}

@Immutable
data class NeighborhoodPreviewUiModel(
    val id: String,
    val name: String,
    val listingCount: Int,
    val imageUrl: String,
)

@Immutable
data class UserProfilePreviewUiModel(
    val fullName: String,
    val phoneNumber: String,
    val cityLabel: String,
    val avatarUrl: String,
    val favoriteNeighborhoodsLabel: String,
    val savedCount: Int,
    val appVersion: String,
)

object DevSampleFixtures {
    private const val IMG_GOLSAR_APT =
        "https://lh3.googleusercontent.com/aida/ALJJyrBzbz0JwDX7BmF7A-ttn-KwVtfsj6BWVOOYOoaGs-soO-b6Fk71Z-iqYc08OwozN_W_T3nic33y3HLZu5PZA-D3NpHYkMUI4X6_oeVM72mQnkTE8T5PmeQvxZ0E0KtaqyaRFsexRKoyEVwunZtPaQzl1DZUsld6ppb7ET4dhZh4H56zP_J_FZiEoRp2ah5bglMeApz45pyPK6KHjI8i-zSRrdJQ8rPc-cXD__kcY1bD30PfdqcA2SO9EQ"
    private const val IMG_DEYLAMAN_VILLA =
        "https://lh3.googleusercontent.com/aida/ALJJyrCskXpqUxOdKfuTVtjTUbRwxUmnznTKJcHZfyfATD5ML3XdMA388XFGuEvf4r9sB2I7fsNMwTltAqG6AiHtTXY9xwFfovhZpqMN8vPJqzm6CRd6aNHpsh2UPiDWJBUhyIWWBBXRcnl_aGFF0aot0dNli5bm3I1UjFhJXwSbHEw20SRr_l8TAGkkM4HvzYD138yitsm8Bk7nQcK82Q7-A4Y0I7p74uy-EAsaLwELbOYK4_LIIoE66V8I1TiidJCD"
    private const val IMG_MANZARIEH_APT =
        "https://lh3.googleusercontent.com/aida/ALJJyrCVkeyXg8sGKkE9_RhJw8N-e029IagQwGy4o-SyGtAryXcKb-8JzMrQfhJ1h4r29waLv-VTUvSS2fPk008wKhf84Zmf4rdE13Isp18L2VFcewl8JxH7at0LdfjDSHLvlyKTFU1dG5-RWsbNmzlO0rK7C3HC9jXtlxc5ue5_4uImlCQE_2O-kLKNjzwR55g5a84Tc7OpKTeRfSsFN1sVtTrstyTnQZpgpmkOpy9hN-7MqAnj_hnAfviRBKWFYwo"
    private const val IMG_MOALLEM_PENTHOUSE =
        "https://lh3.googleusercontent.com/aida/ALJJyrBeBPCzEw4cnIVV3cjQqlzoB9lggLF4q3Vlk6JovYXsCY62qNJq9YtJEm20RSyoxl6NTb4x1vlgD3NIHf0pCgGz4LlbJ7ZQX0fvOjeeKTnk4Ny2CSeKQ3372yiUSOhrdDJYcDShQHHMoY84p7KEyKtLJtLXVrklTl7Cb0B4K10HKBBKEWDb5w3l4QbwQ0WuEUJkczQq7U_ye1u2JJ2w9wruon3vLh8xngUAR10mFgnnCdKQGFy7LxhOMC5cuLpgXX0"
    private const val IMG_GOLSAR_HOOD =
        "https://lh3.googleusercontent.com/aida/ALJJyrBmaGRGcV6QZpbR06275CuONfXQ3-hODEM05HvY4kvLGSZrr9ECrzOieWUi53O62iuG1vgIht-QG4P9QX3Ngh5VtGU1MK_h7nDGH9jFXkY6mWPlwSl4grGd_z9OQWOtbrkNBOAgltqzpEy30rlU6jP_JNhSPc24yIa9pm-ka0n6B8wICQxuewEz5pBol7kHk8CbKJa54OKFGoybtG3OA76r3TrUch2HKqAz-5fHv0u0LZj9nzil"
    private const val IMG_MANZARIEH_HOOD =
        "https://lh3.googleusercontent.com/aida/ALJJyrCDZddGCtihMJiEcjQjF3YvbK1lWoQg4qjJJqKPq7SwPXpmwzqsKMJ4_KnSA7TWzGGwnztlxGeG2795BwR0GuiksOvAhK5npzinjzKn4pON6nszHL5bck_kbYaAFgkIse6zvkzQKLOJnot0df-XAcNre2KhcY6dnUZKgxvPHCqDR-GwS2qEufR86-y3W_sHM4Gx5idcDle_v_1lzkTcMq8rTDNDhBJi6rf1KBhwrrcBNA4thJWv6wYko4c"
    private const val IMG_MOALLEM_HOOD =
        "https://lh3.googleusercontent.com/aida/ALJJyrADifI_0WqsjeMUteJZox1KS7oQ8OTiUVNu_jj1iCIq60x3F2gwtofP960Lz0PpME3SY4n27UrYCo16Um0FLBOIleyhcxhpR0I_z2U8MBvR3b05SflTlI8vrIn-0EjJg4IIXWuLAsvtwSpyLQzR61o9UAn9SpbljZTU0s8Wr0fLDkpfJwb0L_0wWOdiSeCpXZDK__IuuUqrzOuBoAuaOVBdMzf-60sQdU9C1OAsboS8xzkJaZwrJhDe"
    private const val IMG_AVATAR =
        "https://lh3.googleusercontent.com/aida/ALJJyrAavKLHZwkG_GIQwkKHSIkvJNHmbmnSGp4tyJilaT2kfXfwK9y2Ye9UPV5_5wymzcQ2ybOH4T1dKQucnvXk3Dvk5n-kqYAPGktir-sCIVqvyhznUihCny-VUph1im0Hh8eKVEB_IQAPPLYk4lcjJ7TgFmIs9i2rMpig3CSozOekug2bR3e5XvZT6ev2cltGuaiHDJNqeRJzUgQIpcno9ekemanrkmm6856ooTE1DIVUHhWoEz-R"

    val homeCategories = listOf(
        "همه",
        "آپارتمان",
        "خانه و ویلا",
        "زمین",
        "مغازه",
        "اجاره",
        "پیش‌فروش",
    )

    val featuredProperties = listOf(
        PropertyPreviewUiModel(
            id = "prop-1",
            title = "آپارتمان مدرن در گلسار",
            neighborhood = "گلسار، رشت",
            category = "آپارتمان",
            transactionType = "فروش",
            priceToman = 8_500_000_000L,
            areaSqm = 120,
            bedrooms = 2,
            relativeDate = "امروز",
            imageUrl = IMG_GOLSAR_APT,
            isFavorite = false,
            isComparable = true,
            shortPriceLabel = "۸.۵ میلیارد",
            locationPrecisionLabel = "مکان دقیق",
            isApproximateLocation = false,
        ),
        PropertyPreviewUiModel(
            id = "prop-2",
            title = "ویلای معمارانه در دیلمان",
            neighborhood = "دیلمان، رشت",
            category = "خانه و ویلا",
            transactionType = "فروش",
            priceToman = 12_400_000_000L,
            areaSqm = 240,
            bedrooms = 3,
            relativeDate = "۴ روز پیش",
            imageUrl = IMG_DEYLAMAN_VILLA,
            isFavorite = true,
            isComparable = false,
            shortPriceLabel = "۱۲.۴ میلیارد",
            locationPrecisionLabel = "مکان دقیق",
            isApproximateLocation = false,
        ),
    )

    val latestProperties = listOf(
        PropertyPreviewUiModel(
            id = "prop-3",
            title = "آپارتمان نورگیر در منظریه",
            neighborhood = "منظریه، رشت",
            category = "آپارتمان",
            transactionType = "فروش",
            priceToman = 6_200_000_000L,
            areaSqm = 95,
            bedrooms = 2,
            relativeDate = "دیروز",
            imageUrl = IMG_MANZARIEH_APT,
            isFavorite = true,
            shortPriceLabel = "۶.۲ میلیارد",
            locationPrecisionLabel = "مکان تقریبی",
            isApproximateLocation = true,
        ),
        PropertyPreviewUiModel(
            id = "prop-4",
            title = "پنت‌هاوس تراس‌دار معلم",
            neighborhood = "بلوار معلم، رشت",
            category = "آپارتمان",
            transactionType = "فروش",
            priceToman = 11_800_000_000L,
            areaSqm = 165,
            bedrooms = 3,
            relativeDate = "۳ روز پیش",
            imageUrl = IMG_MOALLEM_PENTHOUSE,
            isFavorite = false,
            shortPriceLabel = "۱۱.۸ میلیارد",
            locationPrecisionLabel = "مکان دقیق",
            isApproximateLocation = false,
        ),
    )

    val searchResultProperties = listOf(
        featuredProperties[0].copy(neighborhood = "گلسار، بلوار سمیه"),
        latestProperties[0].copy(title = "واحد خوش‌نقشه در منظریه"),
        latestProperties[1],
        featuredProperties[1].copy(neighborhood = "شهرک دیلمان، رشت"),
    )

    val neighborhoods = listOf(
        NeighborhoodPreviewUiModel("golsar", "گلسار", 48, IMG_GOLSAR_HOOD),
        NeighborhoodPreviewUiModel("manzarieh", "منظریه", 32, IMG_MANZARIEH_HOOD),
        NeighborhoodPreviewUiModel("moallem", "معلم", 29, IMG_MOALLEM_HOOD),
        NeighborhoodPreviewUiModel("deylaman", "دیلمان", 21, IMG_DEYLAMAN_VILLA),
        NeighborhoodPreviewUiModel("rashtian", "رشتیان", 18, IMG_MOALLEM_PENTHOUSE),
        NeighborhoodPreviewUiModel("lakani", "لاکانی", 15, IMG_MANZARIEH_APT),
    )

    val suggestedQueries = listOf(
        "آپارتمان در گلسار",
        "خانه ویلایی نزدیک مرکز شهر",
        "زمین مسکونی",
        "مغازه برای اجاره",
        "آپارتمان نوساز",
    )

    val devUserProfile = UserProfilePreviewUiModel(
        fullName = "آرمان رضایی",
        phoneNumber = "۰۹۱۱۴۸۲۱۹۰۴",
        cityLabel = "رشت، گیلان",
        avatarUrl = IMG_AVATAR,
        favoriteNeighborhoodsLabel = "گلسار، دیلمان",
        savedCount = 3,
        appVersion = "نسخه ۱.۰",
    )
}

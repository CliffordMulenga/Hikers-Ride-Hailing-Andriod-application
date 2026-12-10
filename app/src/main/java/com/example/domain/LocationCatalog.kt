package com.example.domain

data class ZambianLocation(
    val id: String,
    val name: String,
    val province: String,
    val country: String = "Zambia",
    val isActive: Boolean = true
)

data class HighwayCorridor(
    val title: String,
    val subtitle: String,
    val stopIds: List<String>
)

object LocationCatalog {
    val locations: List<ZambianLocation> = listOf(
        ZambianLocation("lusaka", "Lusaka", "Lusaka"),
        ZambianLocation("kafue", "Kafue", "Lusaka"),
        ZambianLocation("chongwe", "Chongwe", "Lusaka"),
        ZambianLocation("chirundu", "Chirundu", "Lusaka"),
        ZambianLocation("kabwe", "Kabwe", "Central"),
        ZambianLocation("kapiri_mposhi", "Kapiri Mposhi", "Central"),
        ZambianLocation("mkushi", "Mkushi", "Central"),
        ZambianLocation("serenje", "Serenje", "Central"),
        ZambianLocation("mumbwa", "Mumbwa", "Central"),
        ZambianLocation("ndola", "Ndola", "Copperbelt"),
        ZambianLocation("kitwe", "Kitwe", "Copperbelt"),
        ZambianLocation("chingola", "Chingola", "Copperbelt"),
        ZambianLocation("luanshya", "Luanshya", "Copperbelt"),
        ZambianLocation("mufulira", "Mufulira", "Copperbelt"),
        ZambianLocation("chililabombwe", "Chililabombwe", "Copperbelt"),
        ZambianLocation("mazabuka", "Mazabuka", "Southern"),
        ZambianLocation("monze", "Monze", "Southern"),
        ZambianLocation("choma", "Choma", "Southern"),
        ZambianLocation("kalomo", "Kalomo", "Southern"),
        ZambianLocation("livingstone", "Livingstone", "Southern"),
        ZambianLocation("siavonga", "Siavonga", "Southern"),
        ZambianLocation("nyimba", "Nyimba", "Eastern"),
        ZambianLocation("petauke", "Petauke", "Eastern"),
        ZambianLocation("katete", "Katete", "Eastern"),
        ZambianLocation("chipata", "Chipata", "Eastern"),
        ZambianLocation("mpika", "Mpika", "Muchinga"),
        ZambianLocation("chinsali", "Chinsali", "Muchinga"),
        ZambianLocation("nakonde", "Nakonde", "Muchinga"),
        ZambianLocation("kasama", "Kasama", "Northern"),
        ZambianLocation("mbala", "Mbala", "Northern"),
        ZambianLocation("mansa", "Mansa", "Luapula"),
        ZambianLocation("samfya", "Samfya", "Luapula"),
        ZambianLocation("solwezi", "Solwezi", "North-Western"),
        ZambianLocation("kasempa", "Kasempa", "North-Western"),
        ZambianLocation("kaoma", "Kaoma", "Western"),
        ZambianLocation("mongu", "Mongu", "Western"),
        ZambianLocation("senanga", "Senanga", "Western")
    )

    val popularCorridors: List<HighwayCorridor> = listOf(
        HighwayCorridor(
            title = "Copperbelt Express",
            subtitle = "Lusaka → Kabwe → Kapiri → Ndola → Kitwe",
            stopIds = listOf("lusaka", "kabwe", "kapiri_mposhi", "ndola", "kitwe")
        ),
        HighwayCorridor(
            title = "Great North Road",
            subtitle = "Lusaka → Kabwe → Kapiri → Serenje → Mpika",
            stopIds = listOf("lusaka", "kabwe", "kapiri_mposhi", "serenje", "mpika")
        ),
        HighwayCorridor(
            title = "Southern Tourist Run",
            subtitle = "Lusaka → Mazabuka → Monze → Choma → Livingstone",
            stopIds = listOf("lusaka", "mazabuka", "monze", "choma", "livingstone")
        ),
        HighwayCorridor(
            title = "Great East Highway",
            subtitle = "Lusaka → Nyimba → Petauke → Katete → Chipata",
            stopIds = listOf("lusaka", "nyimba", "petauke", "katete", "chipata")
        )
    )

    private val byId = locations.associateBy { it.id }

    fun findById(id: String): ZambianLocation? = byId[id]

    fun nameFor(id: String): String = byId[id]?.name ?: id

    fun search(query: String): List<ZambianLocation> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return locations.filter { it.isActive }
        return locations.filter {
            it.isActive && (
                it.name.lowercase().contains(trimmed) ||
                    it.province.lowercase().contains(trimmed)
                )
        }
    }
}

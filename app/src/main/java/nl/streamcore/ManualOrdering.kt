package nl.streamcore

import androidx.room.withTransaction

enum class ManualMove { UP, DOWN, FIRST }

/** Only identity/rank metadata is written. Seed ranks inside SQLite, never load the catalog into UI memory. */
class ManualOrdering(private val db:CatalogDb) {
    suspend fun move(source:String,kind:String,group:String?,target:String,move:ManualMove,countryLevel:Boolean=false) {
        val scope=if(countryLevel)"COUNTRY" else if(group==null)"GROUP" else "ITEM"
        val category=group.orEmpty()
        val dao=db.catalog()
        db.withTransaction {
            val country=if(scope=="GROUP")dao.countryForGroup(source,kind,target) ?: return@withTransaction else ""
            when(scope){
                "COUNTRY"->dao.seedCountryOrder(source,kind)
                "GROUP"->dao.seedGroupOrder(source,kind)
                else->dao.seedItemOrder(source,kind,category)
            }
            val rank=dao.manualRank(source,kind,scope,category,target) ?: return@withTransaction
            if(move==ManualMove.FIRST){
                val min=dao.minManualRank(source,kind,scope,category,country) ?: return@withTransaction
                if(rank!=min && min>Long.MIN_VALUE)dao.updateManualRank(source,kind,scope,category,target,min-1)
            }else{
                val neighbor=dao.manualNeighbor(source,kind,scope,category,rank,move==ManualMove.UP,country) ?: return@withTransaction
                val other=dao.manualRank(source,kind,scope,category,neighbor) ?: return@withTransaction
                dao.updateManualRank(source,kind,scope,category,target,other)
                dao.updateManualRank(source,kind,scope,category,neighbor,rank)
            }
        }
    }
}

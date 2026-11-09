package org.sqlite.database.sqlite

class SQLiteCustomFunction {
    @JvmField val name: String = ""
    @JvmField val numArgs: Int = 0
    fun dispatchCallback(args: Array<String>) {}
}

class SQLiteConnection {
    @JvmField var mConnectionPtr: Long = 0L
}

class SQLiteConnectionPool
class SQLiteDatabase
class SQLiteDebug
class SQLiteStatement
class SQLiteQuery
class SQLiteCursor

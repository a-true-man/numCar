package iam699030.gmail.car

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.navigation.NavigationView
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity(), NavigationView.OnNavigationItemSelectedListener {

    // --- Views ---
    private lateinit var etLicenseNumber: EditText
    private lateinit var loadingOverlay: FrameLayout
    private lateinit var tvLoadingMessage: TextView
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navigationView: NavigationView
    private lateinit var toolbar: Toolbar
    private lateinit var recentSearchesContainer: LinearLayout
    private lateinit var tvNoRecentSearches: TextView
    private lateinit var tvDbStatus: TextView

    // --- Database ---
    private var database: SQLiteDatabase? = null
    private val INTERNAL_DB_NAME = "local_car_database.db"

    // --- SharedPreferences & Constants ---
    private val PREFS_NAME = "VehicleSearchPrefs"
    private val INTERNAL_DB_PATH_KEY = "internal_db_path"
    private val SAVED_DB_NAME_KEY = "saved_db_name"
    private val RECENT_SEARCHES_KEY = "recent_searches"
    private val MAX_RECENT_SEARCHES = 5

    private val pickDbFileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                importDatabaseFromUri(uri)
            }
        } else {
            Toast.makeText(this, getString(R.string.file_not_selected), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // --- Find Views ---
        val licensePlateLayout = findViewById<View>(R.id.license_plate_view)
        etLicenseNumber = licensePlateLayout.findViewById(R.id.et_license_number)
        loadingOverlay = findViewById(R.id.loading_overlay)
        tvLoadingMessage = findViewById(R.id.tvLoadingMessage)
        drawerLayout = findViewById(R.id.drawer_layout)
        navigationView = findViewById(R.id.nav_view)
        toolbar = findViewById(R.id.toolbar)
        recentSearchesContainer = findViewById(R.id.ll_recent_searches_container)
        tvNoRecentSearches = findViewById(R.id.tv_no_recent_searches)

        // Find the status TextView inside the NavigationView's header
        val headerView = navigationView.getHeaderView(0)
        tvDbStatus = headerView.findViewById(R.id.tv_db_status_header)

        // --- Setup ---
        setupToolbarAndDrawer()
        setupLicensePlateInput()
        loadInternalDatabase()
        loadAndDisplayRecentSearches()
    }

    private fun setupToolbarAndDrawer() {
        setSupportActionBar(toolbar)
        val toggle = ActionBarDrawerToggle(
            this, drawerLayout, toolbar,
            R.string.navigation_drawer_open, R.string.navigation_drawer_close
        )
        drawerLayout.addDrawerListener(toggle)
        toggle.syncState()
        navigationView.setNavigationItemSelectedListener(this)
    }

    private fun setupLicensePlateInput() {
        etLicenseNumber.addTextChangedListener(object : TextWatcher {
            private var isFormatting: Boolean = false
            private var deletingHyphen: Boolean = false
            private var hyphenStart: Int = 0

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                if (isFormatting) return
                if (count == 1 && after == 0 && (s?.get(start) == '-')) {
                    deletingHyphen = true
                    hyphenStart = start
                } else {
                    deletingHyphen = false
                }
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                if (isFormatting) return
                isFormatting = true

                if (deletingHyphen && hyphenStart > 0) {
                    s?.delete(hyphenStart - 1, hyphenStart)
                }

                val originalText = s.toString().replace("-", "")
                val formattedText = StringBuilder()

                when (originalText.length) {
                    in 1..2 -> formattedText.append(originalText)
                    in 3..5 -> {
                        formattedText.append(originalText.substring(0, 2))
                        formattedText.append("-")
                        formattedText.append(originalText.substring(2))
                    }
                    in 6..7 -> {
                        formattedText.append(originalText.substring(0, 2))
                        formattedText.append("-")
                        formattedText.append(originalText.substring(2, 5))
                        formattedText.append("-")
                        formattedText.append(originalText.substring(5))
                    }
                    8 -> {
                        formattedText.append(originalText.substring(0, 3))
                        formattedText.append("-")
                        formattedText.append(originalText.substring(3, 5))
                        formattedText.append("-")
                        formattedText.append(originalText.substring(5))
                    }
                }

                s?.replace(0, s.length, formattedText.toString())
                isFormatting = false
            }
        })

        etLicenseNumber.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                val carNumber = etLicenseNumber.text.toString().replace("-", "").trim()
                if (carNumber.isNotEmpty()) {
                    searchCar(carNumber)
                } else {
                    Toast.makeText(this, getString(R.string.enter_car_number), Toast.LENGTH_SHORT).show()
                }
                return@setOnEditorActionListener true
            }
            return@setOnEditorActionListener false
        }
    }

    // --- Recent Searches Logic ---
    private fun saveRecentSearch(carNumber: String) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val gson = Gson()
        val json = prefs.getString(RECENT_SEARCHES_KEY, null)
        val type = object : TypeToken<MutableList<String>>() {}.type
        val recentSearches: MutableList<String> = if (json == null) mutableListOf() else gson.fromJson(json, type)

        recentSearches.remove(carNumber)
        recentSearches.add(0, carNumber)

        while (recentSearches.size > MAX_RECENT_SEARCHES) {
            recentSearches.removeAt(recentSearches.lastIndex)
        }

        val updatedJson = gson.toJson(recentSearches)
        prefs.edit().putString(RECENT_SEARCHES_KEY, updatedJson).apply()
    }

    private fun loadAndDisplayRecentSearches() {
        recentSearchesContainer.removeAllViews()
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val gson = Gson()
        val json = prefs.getString(RECENT_SEARCHES_KEY, null)

        if (json == null) {
            tvNoRecentSearches.visibility = View.VISIBLE
            return
        }

        val type = object : TypeToken<List<String>>() {}.type
        val recentSearches: List<String> = gson.fromJson(json, type)

        if (recentSearches.isEmpty()) {
            tvNoRecentSearches.visibility = View.VISIBLE
        } else {
            tvNoRecentSearches.visibility = View.GONE
            val inflater = LayoutInflater.from(this)
            for (carNumber in recentSearches) {
                val itemView = inflater.inflate(R.layout.item_recent_search, recentSearchesContainer, false)
                val tvCarNumber: TextView = itemView.findViewById(R.id.tv_recent_car_number)
                tvCarNumber.text = formatLicensePlate(carNumber)

                itemView.setOnClickListener {
                    searchCar(carNumber)
                }
                recentSearchesContainer.addView(itemView)
            }
        }
    }

    // --- Database Logic ---
    private fun searchCar(carNumber: String) {
        if (database == null || !database!!.isOpen) {
            Toast.makeText(this, getString(R.string.not_db_loded), Toast.LENGTH_LONG).show()
            return
        }

        GlobalScope.launch(Dispatchers.IO) {
            val carDetailsMap = HashMap<String, String>()
            val cursor = database?.rawQuery("SELECT * FROM cars WHERE mispar_rechev = ?", arrayOf(carNumber))

            cursor?.use {
                if (it.moveToFirst()) {
                    val columnNames = it.columnNames
                    for (i in columnNames.indices) {
                        val columnName = columnNames[i]
                        val columnValue = it.getString(i) ?: ""
                        carDetailsMap[columnName] = columnValue
                    }
                }
            }

            withContext(Dispatchers.Main) {
                if (carDetailsMap.isNotEmpty()) {
                    saveRecentSearch(carNumber)
                    loadAndDisplayRecentSearches()
                    etLicenseNumber.text.clear()

                    val intent = Intent(this@MainActivity, ResultsActivity::class.java)
                    intent.putExtra("EXTRA_CAR_DETAILS_MAP", carDetailsMap)
                    startActivity(intent)
                } else {
                    Toast.makeText(this@MainActivity, getString(R.string.not_fonde_car), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun importDatabaseFromUri(uri: Uri) {
        showLoadingOverlay("מייבא מאגר...")
        drawerLayout.closeDrawer(navigationView)
        database?.close()
        database = null

        GlobalScope.launch(Dispatchers.IO) {
            try {
                val internalDbFile = File(filesDir, INTERNAL_DB_NAME)
                contentResolver.openInputStream(uri)?.use { inputStream ->
                    FileOutputStream(internalDbFile).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
                database = SQLiteDatabase.openDatabase(internalDbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)

                val fileName = getFileName(uri)
                saveDbInfo(internalDbFile.absolutePath, fileName)

                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Database '$fileName' היבוא הושלם בהצלחה.", Toast.LENGTH_SHORT).show()
                    tvDbStatus.text = "המאגר נטען: $fileName"
                    hideLoadingOverlay()
                    drawerLayout.closeDrawer(navigationView)
                }
            } catch (e: Exception) {
                Log.e("MainActivity", "Error importing database from URI", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, getString(R.string.statos_db_inpot_error1), Toast.LENGTH_LONG).show()
                    tvDbStatus.text = getString(R.string.statos_db_inpot_error)
                    hideLoadingOverlay()
                    drawerLayout.closeDrawer(navigationView)
                }
            }
        }
    }

    private fun loadInternalDatabase() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dbPath = prefs.getString(INTERNAL_DB_PATH_KEY, null)
        val dbName = prefs.getString(SAVED_DB_NAME_KEY, null)

        if (dbPath != null) {
            val dbFile = File(dbPath)
            if (dbFile.exists()) {
                try {
                    database = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)
                    tvDbStatus.text = "getString(R.string.statos_db_ok): $dbName"
                } catch (e: Exception) {
                    Log.e("MainActivity", "Error opening internal database", e)
                    tvDbStatus.text = getString(R.string.statos_db_error)
                }
            } else {
                tvDbStatus.text = getString(R.string.statos_db_not_salectd)
            }
        } else {
            tvDbStatus.text = getString(R.string.statos_db_not_loaded)
        }
    }

    private fun saveDbInfo(path: String, name: String) {
        val editor = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        editor.putString(INTERNAL_DB_PATH_KEY, path)
        editor.putString(SAVED_DB_NAME_KEY, name)
        editor.apply()
    }

    // --- Helper & Lifecycle Methods ---
    private fun formatLicensePlate(number: String): String {
        return when (number.length) {
            7 -> "${number.substring(0, 2)}-${number.substring(2, 5)}-${number.substring(5)}"
            8 -> "${number.substring(0, 3)}-${number.substring(3, 5)}-${number.substring(5)}"
            else -> number
        }
    }

    // --- הוספה חדשה: הפונקציה לפתיחת הקישור ---
    private fun openWebsiteUrl() {
        val url = getString(R.string.url)
        if (url.isNullOrBlank()) {
            Toast.makeText(this, "כתובת האתר אינה מוגדרת", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "לא ניתן לפתוח את הדפדפן", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }




    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.nav_home -> drawerLayout.closeDrawer(navigationView)
            R.id.nav_load_db -> openFilePicker()
            R.id.nav_about -> {
                Toast.makeText(this, getString(R.string.about), Toast.LENGTH_LONG).show()
                drawerLayout.closeDrawer(navigationView)
            }
            R.id.nav_exit -> {
                openWebsiteUrl() // קורא לפונקציה שיצרנו
                drawerLayout.closeDrawer(navigationView) // סוגר את התפריט
            }
        }
        return true
    }



    override fun onBackPressed() {
        if (drawerLayout.isDrawerOpen(navigationView)) {
            drawerLayout.closeDrawer(navigationView)
        } else {
            super.onBackPressed()
        }
    }

    private fun openFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/x-sqlite3", "application/octet-stream", "application/vnd.sqlite3"))
        }
        pickDbFileLauncher.launch(intent)
    }

    private fun showLoadingOverlay(message: String) {
        loadingOverlay.visibility = View.VISIBLE
        tvLoadingMessage.text = message
    }

    private fun hideLoadingOverlay() {
        loadingOverlay.visibility = View.GONE
    }

    private fun getFileName(uri: Uri): String {
        var result: String? = null
        if (uri.scheme == "content") {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        result = cursor.getString(nameIndex)
                    }
                }
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/')
            if (cut != null && cut != -1) {
                result = result?.substring(cut + 1)
            }
        }
        return result ?: getString(R.string.Unknown)
    }

    override fun onDestroy() {
        super.onDestroy()
        database?.close()
    }
}
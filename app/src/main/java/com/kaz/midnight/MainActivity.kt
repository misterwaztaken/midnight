package com.kaz.midnight

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SearchView
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.navigation.NavigationView
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var adapter: DreamAdapter
    private lateinit var db: AppDatabase
    private lateinit var emptyState: TextView

    // search/filter state
    private var currentSearchQuery = ""
    private var activeFilterTagIds = mutableListOf<Int>()
    private var isFilterFavoriteOnly = false
    private var searchView: SearchView? = null
    private var searchMenuItem: MenuItem? = null
    private val refreshGeneration = AtomicInteger(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        // apply saved theme before any views inflate
        val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
        val savedTheme = prefs.getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_YES)
        AppCompatDelegate.setDefaultNightMode(savedTheme)

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        if (savedInstanceState != null) {
            currentSearchQuery = savedInstanceState.getString(KEY_SEARCH_QUERY, "") ?: ""
            activeFilterTagIds.addAll(
                savedInstanceState.getIntegerArrayList(KEY_FILTER_TAG_IDS) ?: emptyList()
            )
            isFilterFavoriteOnly = savedInstanceState.getBoolean(KEY_FILTER_FAVORITE_ONLY, false)
        }

        val done = getSharedPreferences("setup", MODE_PRIVATE)
            .getBoolean("done", false)

        if (!done && savedInstanceState == null) {
            startActivity(Intent(this, SetupActivity::class.java))
        }

        db = AppDatabase.getDatabase(this)

        // toolbar + drawer setup
        val toolbar: androidx.appcompat.widget.Toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)

        drawerLayout = findViewById(R.id.drawer_layout)
        val navView: NavigationView = findViewById(R.id.nav_view)

        val toggle = ActionBarDrawerToggle(
            this, drawerLayout, toolbar,
            R.string.navigation_drawer_open,
            R.string.navigation_drawer_close
        )
        drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        // dream list recycler
        val recyclerView: RecyclerView = findViewById(R.id.recyclerViewDreams)
        adapter = DreamAdapter(emptyList()) { dream ->
            val intent = Intent(this, EditDreamActivity::class.java)
            intent.putExtra("DREAM_ID", dream.id)
            startActivity(intent)
        }
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)

        // add dream button
        findViewById<FloatingActionButton>(R.id.fabAddDream).setOnClickListener {
            val intent = Intent(this, EditDreamActivity::class.java)
            intent.putExtra("DREAM_ID", -1)
            startActivity(intent)
        }

        emptyState = findViewById(R.id.txtEmptyState)

        // drawer menu clicks
        navView.setNavigationItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_all_dreams -> {
                    activeFilterTagIds.clear()
                    isFilterFavoriteOnly = false
                    currentSearchQuery = ""
                    searchView?.setQuery("", false)
                    searchMenuItem?.collapseActionView()
                    refreshList()
                }
                R.id.nav_manage_tags -> startActivity(Intent(this, TagsActivity::class.java))
                R.id.nav_settings -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            drawerLayout.closeDrawer(GravityCompat.START)
            true
        }
    }

    // search stuff
    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        val searchItem = menu?.findItem(R.id.action_search)
        val searchView = searchItem?.actionView as SearchView
        searchMenuItem = searchItem
        this.searchView = searchView

        // restore any active search without triggering a duplicate refresh
        if (currentSearchQuery.isNotEmpty()) {
            searchItem?.expandActionView()
        }
        searchView.setQuery(currentSearchQuery, false)

        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false
            override fun onQueryTextChange(newText: String?): Boolean {
                currentSearchQuery = newText ?: ""
                refreshList()
                return true
            }
        })
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_filter_tags) {
            showFilterDialog()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // filter dialog
    private fun showFilterDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_filter_dreams, null)
        val dialog = AlertDialog.Builder(this).setView(dialogView).create()

        // get rid of the ugly gray bg behind the dialog corners
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val chipGroup = dialogView.findViewById<ChipGroup>(R.id.filterChipGroup)
        val checkFavorite = dialogView.findViewById<MaterialCheckBox>(R.id.checkFilterFavorite)
        val btnApply = dialogView.findViewById<Button>(R.id.btnApplyFilter)

        checkFavorite.isChecked = isFilterFavoriteOnly
        val selectedTagIds = activeFilterTagIds.toMutableSet()

        // load tags into the chip group
        Thread {
            val allTags = db.dreamDao().getAllTags()
            runOnUiThread {
                allTags.forEach { tag ->
                    val chip = Chip(this)
                    chip.text = tag.name
                    chip.isCheckable = true
                    chip.isChecked = selectedTagIds.contains(tag.id)

                    chip.setOnCheckedChangeListener { _, isChecked ->
                        if (isChecked) selectedTagIds.add(tag.id)
                        else selectedTagIds.remove(tag.id)
                    }
                    chipGroup.addView(chip)
                }
            }
        }.start()

        btnApply.setOnClickListener {
            activeFilterTagIds.clear()
            activeFilterTagIds.addAll(selectedTagIds)
            isFilterFavoriteOnly = checkFavorite.isChecked
            refreshList()
            dialog.dismiss()
        }
        dialog.show()
    }

    private fun showLocked() {
        findViewById<RecyclerView>(R.id.recyclerViewDreams).visibility = View.GONE
        emptyState.text = "Dreams are locked. Tap to unlock."
        emptyState.visibility = View.VISIBLE
        emptyState.setOnClickListener {
            val intent = Intent(this, PinActivity::class.java).putExtra("SETTING_PIN", false)
            startActivity(intent)
        }
    }

    // refresh the dream list
    private fun refreshList() {
        val generation = refreshGeneration.incrementAndGet()
        val mode = DreamLock.loadMode(this)
        if (!DreamLock.canView(mode, dreamIsLocked = false)) {
            showLocked()
            return
        }
        emptyState.setOnClickListener(null)

        val query = currentSearchQuery
        val favoriteOnly = isFilterFavoriteOnly
        val requestedTagIds = activeFilterTagIds.toList()

        Thread {
            // drop tag filters for tags that have since been deleted
            val existingTagIds = if (requestedTagIds.isEmpty()) {
                emptySet()
            } else {
                db.dreamDao().getAllTags().map { it.id }.toSet()
            }
            val activeTagIds = requestedTagIds.filter { it in existingTagIds }
            val removedTagIds = requestedTagIds.filter { it !in existingTagIds }.toSet()

            // grab dreams based on current search/filters
            val results = if (activeTagIds.isEmpty()) {
                db.dreamDao().getDreamsFilteredByFavorite(if (favoriteOnly) 1 else 0)
                    .filter { matchesDreamQuery(it.content, query) }
            } else {
                db.dreamDao().getDreamsByTags(activeTagIds)
                    .filter { matchesDreamQuery(it.content, query) }
                    .filter { !favoriteOnly || it.isFavorite }
                    .distinctBy { it.id }
            }

            // gotta fetch tags for each dream manually since room ignores that field
            results.forEach { dream ->
                dream.tags = db.dreamDao().getTagsForDream(dream.id)
            }

            // distinguish "no dreams at all" from "nothing matches the search/filters"
            val hasAnyDreams = results.isNotEmpty() || db.dreamDao().countDreams() > 0

            // update the list on screen
            runOnUiThread {
                if (generation != refreshGeneration.get()) return@runOnUiThread
                if (removedTagIds.isNotEmpty()) {
                    activeFilterTagIds.removeAll { it in removedTagIds }
                }
                val isEmpty = results.isEmpty()
                val rv = findViewById<RecyclerView>(R.id.recyclerViewDreams)
                adapter.updateList(results)
                rv.visibility = if (isEmpty) View.GONE else View.VISIBLE
                if (isEmpty) {
                    emptyState.setText(
                        if (hasAnyDreams) R.string.empty_state_no_matches else R.string.empty_state
                    )
                }
                emptyState.visibility = if (isEmpty) View.VISIBLE else View.GONE
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SEARCH_QUERY, currentSearchQuery)
        outState.putIntegerArrayList(KEY_FILTER_TAG_IDS, ArrayList(activeFilterTagIds))
        outState.putBoolean(KEY_FILTER_FAVORITE_ONLY, isFilterFavoriteOnly)
    }

    override fun onBackPressed() {
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START)
        } else {
            super.onBackPressed()
        }
    }

    companion object {
        private const val KEY_SEARCH_QUERY = "search_query"
        private const val KEY_FILTER_TAG_IDS = "filter_tag_ids"
        private const val KEY_FILTER_FAVORITE_ONLY = "filter_favorite_only"
    }
}

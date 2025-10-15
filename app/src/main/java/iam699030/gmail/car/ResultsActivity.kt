package iam699030.gmail.car

import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar

class ResultsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_results)

        val toolbar: Toolbar = findViewById(R.id.toolbar_results)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "פרטי הרכב"

        val carDetailsMap = intent.getSerializableExtra("EXTRA_CAR_DETAILS_MAP") as? HashMap<String, String>

        if (carDetailsMap == null) {
            findViewById<TextView>(R.id.tv_commercial_name).text = "שגיאה בקבלת נתונים"
            return
        }

        // --- איתור כל הרכיבים ב-Layout ---
        // (כולל השינויים שלך והרכיבים החדשים)
        displayCarImage(carDetailsMap) // שינוי שלך שנשמר
        val tvCommercialName: TextView = findViewById(R.id.tv_commercial_name)
        val tvFinishLevel: TextView = findViewById(R.id.tv_finish_level)
        val importantDetailsLayout: LinearLayout = findViewById(R.id.ll_important_details)
        val licensePlateView = findViewById<View>(R.id.license_plate_display_view)
        val tvLicenseNumber: TextView = licensePlateView.findViewById(R.id.tv_license_number_display)

        // --- איתור הרכיבים החדשים של התפריט הנפתח ---
        val expandableHeader: RelativeLayout = findViewById(R.id.expandable_header)
        val additionalDetailsLayout: LinearLayout = findViewById(R.id.ll_additional_details_content)
        val expandArrow: ImageView = findViewById(R.id.iv_expand_arrow)


        // --- הצבת נתונים בסיסיים (ללא שינוי) ---
        tvCommercialName.text = carDetailsMap["kinuy_mishari"] ?: "לא צוין"
        tvFinishLevel.text = carDetailsMap["ramat_gimur"]
        val licenseNumber = carDetailsMap["mispar_rechev"] ?: ""
        tvLicenseNumber.text = formatLicensePlate(licenseNumber)


        // --- הכנת מפת נתונים להצגה דינמית ---
        val detailsToDisplay = carDetailsMap.toMutableMap()
        detailsToDisplay.remove("kinuy_mishari")
        detailsToDisplay.remove("ramat_gimur")
        detailsToDisplay.remove("mispar_rechev")

        val inflater = LayoutInflater.from(this)

        // --- רשימת הפרטים החשובים (ללא שינוי) ---
        val importantKeys = listOf(
            "tokef_dt", "mivchan_acharon_dt", "shnat_yitzur",
            "moed_aliya_lakvish", "baalut", "tzeva_rechev"
        )
        for (key in importantKeys) {
            val value = detailsToDisplay[key]
            if (!value.isNullOrEmpty()) {
                val listItemView = inflater.inflate(R.layout.item_car_detail_list, importantDetailsLayout, false)
                val iconView: ImageView = listItemView.findViewById(R.id.iv_list_item_icon)
                val labelView: TextView = listItemView.findViewById(R.id.tv_list_item_label)
                val valueView: TextView = listItemView.findViewById(R.id.tv_list_item_value)
                iconView.setImageResource(getIconForDetail(key))
                labelView.text = getColumnDisplayName(key)
                valueView.text = value
                importantDetailsLayout.addView(listItemView)
                detailsToDisplay.remove(key)
            }
        }

        // --- החלפת הלוגיקה של GridLayout בלוגיקה של רשימה נפתחת ---
        // במקום למלא רשת אריחים, נמלא את הרשימה הנסתרת
        for ((key, value) in detailsToDisplay) {
            if (value.isNullOrEmpty()) continue

            // נשתמש ב-Layout של שורה (item_car_detail_list) במקום ב-Layout של אריח
            val listItemView = inflater.inflate(R.layout.item_car_detail_list, additionalDetailsLayout, false)

            val iconView: ImageView = listItemView.findViewById(R.id.iv_list_item_icon)
            val labelView: TextView = listItemView.findViewById(R.id.tv_list_item_label)
            val valueView: TextView = listItemView.findViewById(R.id.tv_list_item_value)

            iconView.setImageResource(getIconForDetail(key))
            labelView.text = getColumnDisplayName(key)
            valueView.text = value

            // הוספת השורה למיכל הנסתר
            additionalDetailsLayout.addView(listItemView)
        }

        // --- הוספת OnClickListener לכותרת של התפריט הנפתח ---
        expandableHeader.setOnClickListener {
            if (additionalDetailsLayout.visibility == View.GONE) {
                additionalDetailsLayout.visibility = View.VISIBLE
                expandArrow.animate().rotation(180f).setDuration(300).start()
            } else {
                additionalDetailsLayout.visibility = View.GONE
                expandArrow.animate().rotation(0f).setDuration(300).start()
            }
        }
    }


    // --- כל שאר הפונקציות שלך נשמרות ללא שינוי ---

    private fun displayCarImage(carDetailsMap: HashMap<String, String>) {
        val carImageView: ImageView = findViewById(R.id.iv_car_image)
        val pulseAnim = AnimationUtils.loadAnimation(this, R.anim.pulse_animation)
        carImageView.startAnimation(pulseAnim)

        val manufacturer = carDetailsMap["tozeret_nm"]?.toLowerCase()?.replace(" ", "_")
        val model = carDetailsMap["degem_nm"]?.toLowerCase()?.replace(" ", "_")

        var resourceId = 0
        if (manufacturer != null && model != null) {
            val imageName = "${manufacturer}_${model}"
            resourceId = resources.getIdentifier(imageName, "drawable", packageName)
        }

        if (resourceId != 0) {
            carImageView.clearAnimation()
            carImageView.scaleType = ImageView.ScaleType.CENTER_CROP
            carImageView.setPadding(0, 0, 0, 0)
            carImageView.setImageResource(resourceId)
        }
    }

    private fun getIconForDetail(key: String): Int {
        return when (key) {
            "shnat_yitzur" -> R.drawable.ic_calendar
            "tzeva_rechev" -> R.drawable.ic_color_palette
            "baalut" -> R.drawable.ic_key
            "degem_manoa" -> R.drawable.ic_engine
            "sug_delek_nm" -> R.drawable.ic_fuel
            "tokef_dt", "mivchan_acharon_dt", "moed_aliya_lakvish" -> R.drawable.ic_date
            "ramat_eivzur_betihuty" -> R.drawable.ic_shield
            else -> R.drawable.ic_tag
        }
    }

    private fun formatLicensePlate(number: String): String {
        return when (number.length) {
            7 -> "${number.substring(0, 2)}-${number.substring(2, 5)}-${number.substring(5)}"
            8 -> "${number.substring(0, 3)}-${number.substring(3, 5)}-${number.substring(5)}"
            else -> number
        }
    }

    private fun getColumnDisplayName(columnName: String): String {
        return when (columnName) {
            "mispar_rechev" -> "מספר רכב"
            "tozeret_cd" -> "קוד יצרן"
            "sug_degem" -> "סוג דגם"
            "tozeret_nm" -> "שם יצרן"
            "degem_cd" -> "קוד דגם"
            "degem_nm" -> "שם דגם"
            "ramat_gimur" -> "רמת גימור"
            "ramat_eivzur_betihuty" -> "רמת אבזור בטיחותי"
            "kvutzat_zihum" -> "קבוצת זיהום"
            "shnat_yitzur" -> "שנת ייצור"
            "degem_manoa" -> "דגם מנוע"
            "mivchan_acharon_dt" -> "ביצוע טסט קודם"
            "tokef_dt" -> "טסט עד"
            "baalut" -> "בעלות"
            "misgeret" -> "מסגרת"
            "tzeva_cd" -> "קוד צבע"
            "tzeva_rechev" -> "צבע רכב"
            "zmig_kidmi" -> "צמיג קדמי"
            "zmig_ahori" -> "צמיג אחורי"
            "sug_delek_nm" -> "סוג דלק"
            "horaat_rishum" -> "הוראת רישום"
            "moed_aliya_lakvish" -> "מועד עלייה לכביש"
            "kinuy_mishari" -> "כינוי מסחרי"
            else -> columnName
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
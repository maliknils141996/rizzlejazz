package com.jazzcash.notifier;

import android.Manifest;
import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int SMS_PERMISSION_REQ_CODE = 202;

    private TextView tvLicenseBadge;
    private Button btnSoundToggle;
    private LinearLayout llNotifBanner;
    private TextView tvBannerTitle;
    private TextView tvBannerSubtitle;
    private Button btnEnableNotif;

    // Top Total Hero Card
    private TextView tvPeriodTag;
    private TextView tvNetBalance;
    private TextView tvTotalInflowSummary;
    private TextView tvTotalOutflowSummary;
    private Button btnShareSummary;

    // Horizontal Scrollable Account Ledgers (All Banks & Wallets)
    private LinearLayout llAccountLedgersContainer;
    private final List<BankOption> allBankOptions = new ArrayList<>();

    // Filter Buttons
    private Button btnFilterToday;
    private Button btnFilterYesterday;
    private Button btnFilterMonth;
    private Button btnFilterCalendar;
    private TextView tvDateRangeLabel;

    private Button btnDownloadPdf;
    private Button btnDownloadPdfHero;

    private LinearLayout llEmptyState;
    private LinearLayout llTransactionsList;
    private Spinner spinnerBankFilter;
    private EditText etSearchTransactions;
    private TextView btnClearSearch;

    private String selectedBankFilter = "all";
    private String currentSearchQuery = "";
    private List<DatabaseHelper.TransactionItem> loadedTransactions = new ArrayList<>();

    public static class BankOption {
        public final String key;
        public final String label;
        public final int iconResId;

        public BankOption(String key, String label, int iconResId) {
            this.key = key;
            this.label = label;
            this.iconResId = iconResId;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static class BankSpinnerAdapter extends ArrayAdapter<BankOption> {
        private final LayoutInflater inflater;

        public BankSpinnerAdapter(Context context, List<BankOption> items) {
            super(context, 0, items);
            this.inflater = LayoutInflater.from(context);
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            return createItemView(position, convertView, parent);
        }

        @Override
        public View getDropDownView(int position, View convertView, ViewGroup parent) {
            return createItemView(position, convertView, parent);
        }

        private View createItemView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = inflater.inflate(R.layout.item_bank_spinner_row, parent, false);
            }
            BankOption item = getItem(position);
            if (item != null) {
                ImageView iv = convertView.findViewById(R.id.ivBankLogo);
                TextView tv = convertView.findViewById(R.id.tvBankName);
                if (iv != null) iv.setImageResource(item.iconResId);
                if (tv != null) tv.setText(item.label);
            }
            return convertView;
        }
    }

    private int selectedFilterIndex = 0; // 0=Today, 1=Yesterday, 2=This Month, 3=Custom Calendar Date
    private String customSelectedDate = null; // "yyyy-MM-dd"

    private final DecimalFormat currencyFmt = new DecimalFormat("#,##0.00");
    private final DecimalFormat intCurrencyFmt = new DecimalFormat("#,##0");

    private BroadcastReceiver refreshReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Security License Verification
        if (!LicenseManager.isLicenseActive(this)) {
            redirectToActivation();
            return;
        }

        setContentView(R.layout.activity_main);

        initViews();
        setupFilterTabs();
        setupClickListeners();
        checkPermissions();

        // Anti-cheating blacklist background sync
        LicenseManager.checkBlacklistAsync(this);
    }

    private void initViews() {
        tvLicenseBadge = findViewById(R.id.tvLicenseBadge);
        btnSoundToggle = findViewById(R.id.btnSoundToggle);
        llNotifBanner = findViewById(R.id.llNotifBanner);
        tvBannerTitle = findViewById(R.id.tvBannerTitle);
        tvBannerSubtitle = findViewById(R.id.tvBannerSubtitle);
        btnEnableNotif = findViewById(R.id.btnEnableNotif);

        tvPeriodTag = findViewById(R.id.tvPeriodTag);
        tvNetBalance = findViewById(R.id.tvNetBalance);
        tvTotalInflowSummary = findViewById(R.id.tvTotalInflowSummary);
        tvTotalOutflowSummary = findViewById(R.id.tvTotalOutflowSummary);
        btnShareSummary = findViewById(R.id.btnShareSummary);
        btnDownloadPdfHero = findViewById(R.id.btnDownloadPdfHero);
        btnDownloadPdf = findViewById(R.id.btnDownloadPdf);

        llAccountLedgersContainer = findViewById(R.id.llAccountLedgersContainer);

        btnFilterToday = findViewById(R.id.btnFilterToday);
        btnFilterYesterday = findViewById(R.id.btnFilterYesterday);
        btnFilterMonth = findViewById(R.id.btnFilterMonth);
        btnFilterCalendar = findViewById(R.id.btnFilterCalendar);
        tvDateRangeLabel = findViewById(R.id.tvDateRangeLabel);

        llEmptyState = findViewById(R.id.llEmptyState);
        llTransactionsList = findViewById(R.id.llTransactionsList);

        // Bank Dropdown Selector
        spinnerBankFilter = findViewById(R.id.spinnerBankFilter);
        setupBankFilterSpinner();

        // Search Controls
        etSearchTransactions = findViewById(R.id.etSearchTransactions);
        btnClearSearch = findViewById(R.id.btnClearSearch);

        updateSoundToggleUI();
        updateLicenseBadge();
    }

    private void updateLicenseBadge() {
        long days = LicenseManager.getRemainingDays(this);
        tvLicenseBadge.setText("🟢 " + days + "d Active");
    }

    private void updateSoundToggleUI() {
        boolean soundOn = VoiceEngine.getInstance(this).isSoundEnabled();
        if (soundOn) {
            btnSoundToggle.setText("🔊 Voice ON");
            btnSoundToggle.setTextColor(Color.parseColor("#6D28D9"));
        } else {
            btnSoundToggle.setText("🔇 Voice OFF");
            btnSoundToggle.setTextColor(Color.parseColor("#94A3B8"));
        }
    }

    private void setupBankFilterSpinner() {
        if (spinnerBankFilter == null) return;

        List<BankOption> options = new ArrayList<>();
        options.add(new BankOption("all", "All Banks & Wallets", R.drawable.ic_bank_all));
        options.add(new BankOption("jazzcash", "JazzCash", R.drawable.ic_bank_jazzcash));
        options.add(new BankOption("easypaisa", "Easypaisa", R.drawable.ic_bank_easypaisa));
        options.add(new BankOption("ubl", "UBL", R.drawable.ic_bank_ubl));
        options.add(new BankOption("hbl", "HBL Bank", R.drawable.ic_bank_hbl));
        options.add(new BankOption("nbp", "National Bank (NBP)", R.drawable.ic_bank_nbp));
        options.add(new BankOption("meezan", "Meezan Bank", R.drawable.ic_bank_meezan));
        options.add(new BankOption("alfalah", "Bank Alfalah", R.drawable.ic_bank_alfalah));
        options.add(new BankOption("allied", "Allied Bank", R.drawable.ic_bank_allied));
        options.add(new BankOption("alhabib", "Bank AL Habib", R.drawable.ic_bank_alhabib));
        options.add(new BankOption("mcb", "MCB Bank", R.drawable.ic_bank_mcb));
        options.add(new BankOption("bop", "Bank of Punjab", R.drawable.ic_bank_bop));
        options.add(new BankOption("askari", "Askari Bank", R.drawable.ic_bank_askari));
        options.add(new BankOption("faysal", "Faysal Bank", R.drawable.ic_bank_faysal));
        options.add(new BankOption("jsbank", "JS Bank", R.drawable.ic_bank_jsbank));
        options.add(new BankOption("soneri", "Soneri Bank", R.drawable.ic_bank_soneri));
        options.add(new BankOption("sadapay", "SadaPay", R.drawable.ic_bank_sadapay));
        options.add(new BankOption("nayapay", "NayaPay", R.drawable.ic_bank_nayapay));
        options.add(new BankOption("bankislami", "BankIslami", R.drawable.ic_bank_bankislami));
        options.add(new BankOption("albaraka", "Al Baraka Bank", R.drawable.ic_bank_albaraka));
        options.add(new BankOption("dib", "Dubai Islamic Bank", R.drawable.ic_bank_dib));
        options.add(new BankOption("scb", "Standard Chartered", R.drawable.ic_bank_scb));

        allBankOptions.clear();
        allBankOptions.addAll(options);

        BankSpinnerAdapter adapter = new BankSpinnerAdapter(this, options);
        spinnerBankFilter.setAdapter(adapter);

        spinnerBankFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                BankOption opt = options.get(position);
                selectedBankFilter = opt.key;
                loadKhataData();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupClickListeners() {
        btnSoundToggle.setOnClickListener(v -> {
            boolean current = VoiceEngine.getInstance(this).isSoundEnabled();
            VoiceEngine.getInstance(this).setSoundEnabled(!current);
            updateSoundToggleUI();
            Toast.makeText(this, !current ? "Soundbox Voice Enabled" : "Soundbox Voice Muted", Toast.LENGTH_SHORT).show();
        });

        // Live Transaction Search Listener
        if (etSearchTransactions != null) {
            etSearchTransactions.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    currentSearchQuery = s.toString();
                    if (btnClearSearch != null) {
                        btnClearSearch.setVisibility(currentSearchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                    }
                    renderTransactionsList();
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        if (btnClearSearch != null) {
            btnClearSearch.setOnClickListener(v -> {
                if (etSearchTransactions != null) {
                    etSearchTransactions.setText("");
                }
            });
        }

        btnEnableNotif.setOnClickListener(v -> handleAllowAllPermissions());

        btnShareSummary.setOnClickListener(v -> shareReportViaWhatsApp());

        View.OnClickListener pdfListener = v -> handleDownloadPdf();
        if (btnDownloadPdf != null) btnDownloadPdf.setOnClickListener(pdfListener);
        if (btnDownloadPdfHero != null) btnDownloadPdfHero.setOnClickListener(pdfListener);
    }

    private void setupFilterTabs() {
        btnFilterToday.setOnClickListener(v -> selectFilterTab(0));
        btnFilterYesterday.setOnClickListener(v -> selectFilterTab(1));
        btnFilterMonth.setOnClickListener(v -> selectFilterTab(2));
        btnFilterCalendar.setOnClickListener(v -> showDatePickerDialog());

        updateTabButtonStyles();
    }

    private void selectFilterTab(int index) {
        selectedFilterIndex = index;
        if (index != 3) {
            btnFilterCalendar.setText("📅 Custom");
        }
        updateTabButtonStyles();
        loadKhataData();
    }

    private void showDatePickerDialog() {
        Calendar cal = Calendar.getInstance();
        DatePickerDialog dialog = new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            cal.set(Calendar.YEAR, year);
            cal.set(Calendar.MONTH, month);
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth);

            SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            SimpleDateFormat displayFmt = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());

            customSelectedDate = keyFmt.format(cal.getTime());
            String displayStr = displayFmt.format(cal.getTime());

            btnFilterCalendar.setText("📅 " + displayStr);
            selectedFilterIndex = 3;
            updateTabButtonStyles();
            loadKhataData();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));

        dialog.show();
    }

    private void updateTabButtonStyles() {
        Button[] tabs = {btnFilterToday, btnFilterYesterday, btnFilterMonth, btnFilterCalendar};
        for (int i = 0; i < tabs.length; i++) {
            if (i == selectedFilterIndex) {
                tabs[i].setBackground(ContextCompat.getDrawable(this, R.drawable.tab_selected));
                tabs[i].setTextColor(Color.WHITE);
                tabs[i].setTypeface(null, Typeface.BOLD);
            } else {
                tabs[i].setBackgroundColor(Color.TRANSPARENT);
                tabs[i].setTextColor(Color.parseColor("#64748B"));
                tabs[i].setTypeface(null, Typeface.NORMAL);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!LicenseManager.isLicenseActive(this)) {
            redirectToActivation();
            return;
        }

        updatePermissionBanner();
        loadKhataData();

        // Live Blacklist Check against payvox.shop (auto-blocks old phone when device changed!)
        LicenseManager.checkBlacklistAsync(this, () -> runOnUiThread(() -> {
            Toast.makeText(MainActivity.this, "🚫 Yeh device block kar di gayi hai (Phone Changed / Admin Block).", Toast.LENGTH_LONG).show();
            redirectToActivation();
        }));

        // Ensure Notification Listener is actively connected for app-only push alerts
        boolean notifAccess = NotificationManagerCompat.getEnabledListenerPackages(this).contains(getPackageName());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && notifAccess) {
            try {
                PaymentNotificationListener.requestRebind(new ComponentName(this, PaymentNotificationListener.class));
            } catch (Exception ignored) {}
        }

        // Register Live Refresh Receiver
        refreshReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                runOnUiThread(() -> loadKhataData());
            }
        };

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(refreshReceiver, new IntentFilter("com.rizzleshop.ACTION_REFRESH_KHATA"), Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(refreshReceiver, new IntentFilter("com.rizzleshop.ACTION_REFRESH_KHATA"));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (refreshReceiver != null) {
            try {
                unregisterReceiver(refreshReceiver);
            } catch (Exception ignored) {}
        }
    }

    private void updatePermissionBanner() {
        boolean runtimePerms = PermissionHelper.hasAllRequiredPermissions(this);
        boolean notifAccess = NotificationManagerCompat.getEnabledListenerPackages(this).contains(getPackageName());

        if (!runtimePerms || !notifAccess) {
            llNotifBanner.setVisibility(View.VISIBLE);
            if (tvBannerTitle != null) tvBannerTitle.setText("⚠️ تمام پرمیشنز آن کریں (Permissions Required)");
            if (tvBannerSubtitle != null) {
                if (!runtimePerms) {
                    tvBannerSubtitle.setText("ادائیگی کی آواز سننے کے لیے SMS پرمیشن الاؤ کریں۔ (Android 13+ میں 3 نقطے ⋮ → Allow restricted settings آن کریں)");
                } else {
                    tvBannerSubtitle.setText("اگر JazzCash کا SMS نہ آئے تو ایپ نوٹیفکیشن پکڑنے کے لیے Notification Access آن کریں۔");
                }
            }
            if (btnEnableNotif != null) {
                btnEnableNotif.setText(!runtimePerms ? "⚡ Allow SMS Permission (الاؤ کریں)" : "🔔 Enable Notification Access (آن کریں)");
            }
        } else {
            llNotifBanner.setVisibility(View.GONE);
        }
    }

    private void handleAllowAllPermissions() {
        if (!PermissionHelper.hasAllRequiredPermissions(this)) {
            PermissionHelper.handleSmartSmsPermission(this);
            return;
        }
        boolean hasNotifAccess = NotificationManagerCompat.getEnabledListenerPackages(this).contains(getPackageName());
        if (!hasNotifAccess) {
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                Toast.makeText(this, "PayVox ko dhoondh kar Notification Access ON karein", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        }
    }

    private void checkPermissions() {
        if (!PermissionHelper.hasAllRequiredPermissions(this)) {
            PermissionHelper.requestAppPermissions(this);
        }
        updatePermissionBanner();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updatePermissionBanner();
        PermissionHelper.onPermissionResult(this);
    }

    public static class ChannelMeta {
        public final String displayName;
        public final int color;

        public ChannelMeta(String displayName, String hexColor) {
            this.displayName = displayName;
            this.color = Color.parseColor(hexColor);
        }
    }

    public static ChannelMeta getChannelMeta(String rawChannel) {
        if (rawChannel == null) return new ChannelMeta("BANK", "#1E293B");
        String ch = rawChannel.toLowerCase().trim();
        if (ch.contains("jazzcash")) return new ChannelMeta("JAZZCASH", "#ED1C24");
        if (ch.contains("easypaisa")) return new ChannelMeta("EASYPAISA", "#00A651");
        if (ch.contains("meezan")) return new ChannelMeta("MEEZAN BANK", "#1A365D");
        if (ch.contains("alfalah")) return new ChannelMeta("BANK ALFALAH", "#002D62");
        if (ch.contains("hbl")) return new ChannelMeta("HBL BANK", "#00593B");
        if (ch.contains("ubl")) return new ChannelMeta("UBL", "#0072CE");
        if (ch.contains("nbp") || ch.contains("national bank")) return new ChannelMeta("NATIONAL BANK NBP", "#005A36");
        if (ch.contains("alhabib") || ch.contains("bahl")) return new ChannelMeta("BANK AL HABIB", "#004B23");
        if (ch.contains("mcb")) return new ChannelMeta("MCB BANK", "#EA580C");
        if (ch.contains("allied") || ch.contains("abl")) return new ChannelMeta("ALLIED BANK", "#0284C7");
        if (ch.contains("bop") || ch.contains("punjab")) return new ChannelMeta("BANK OF PUNJAB", "#EA580C");
        if (ch.contains("askari")) return new ChannelMeta("ASKARI BANK", "#15803D");
        if (ch.contains("faysal")) return new ChannelMeta("FAYSAL BANK", "#7E22CE");
        if (ch.contains("jsbank") || ch.contains("js")) return new ChannelMeta("JS BANK", "#2563EB");
        if (ch.contains("soneri")) return new ChannelMeta("SONERI BANK", "#0284C7");
        if (ch.contains("sadapay")) return new ChannelMeta("SADAPAY", "#0D9488");
        if (ch.contains("nayapay")) return new ChannelMeta("NAYAPAY", "#F97316");
        if (ch.contains("bankislami")) return new ChannelMeta("BANKISLAMI", "#16A34A");
        if (ch.contains("albaraka")) return new ChannelMeta("AL BARAKA", "#1E3A8A");
        if (ch.contains("dib")) return new ChannelMeta("DIB", "#059669");
        if (ch.contains("scb")) return new ChannelMeta("STANDARD CHARTERED", "#0369A1");
        return new ChannelMeta(rawChannel.toUpperCase(), "#334155");
    }

    public static int getBankLogoRes(String rawChannel) {
        if (rawChannel == null) return R.drawable.ic_bank_generic;
        String ch = rawChannel.toLowerCase().trim();
        if (ch.contains("jazzcash")) return R.drawable.ic_bank_jazzcash;
        if (ch.contains("easypaisa")) return R.drawable.ic_bank_easypaisa;
        if (ch.contains("meezan")) return R.drawable.ic_bank_meezan;
        if (ch.contains("alfalah")) return R.drawable.ic_bank_alfalah;
        if (ch.contains("hbl")) return R.drawable.ic_bank_hbl;
        if (ch.contains("ubl")) return R.drawable.ic_bank_ubl;
        if (ch.contains("nbp") || ch.contains("national bank")) return R.drawable.ic_bank_nbp;
        if (ch.contains("alhabib") || ch.contains("bahl")) return R.drawable.ic_bank_alhabib;
        if (ch.contains("mcb")) return R.drawable.ic_bank_mcb;
        if (ch.contains("allied") || ch.contains("abl")) return R.drawable.ic_bank_allied;
        if (ch.contains("bop") || ch.contains("punjab")) return R.drawable.ic_bank_bop;
        if (ch.contains("askari")) return R.drawable.ic_bank_askari;
        if (ch.contains("faysal")) return R.drawable.ic_bank_faysal;
        if (ch.contains("jsbank") || ch.contains("js")) return R.drawable.ic_bank_jsbank;
        if (ch.contains("soneri")) return R.drawable.ic_bank_soneri;
        if (ch.contains("sadapay")) return R.drawable.ic_bank_sadapay;
        if (ch.contains("nayapay")) return R.drawable.ic_bank_nayapay;
        if (ch.contains("bankislami")) return R.drawable.ic_bank_bankislami;
        if (ch.contains("albaraka")) return R.drawable.ic_bank_albaraka;
        if (ch.contains("dib")) return R.drawable.ic_bank_dib;
        if (ch.contains("scb") || ch.contains("standard chartered")) return R.drawable.ic_bank_scb;
        return R.drawable.ic_bank_generic;
    }

    private void loadKhataData() {
        String[] dateRange = computeDateRange(selectedFilterIndex);
        String startDate = dateRange[0];
        String endDate = dateRange[1];
        String label = dateRange[2];

        String periodBadge = "TODAY";
        if (selectedFilterIndex == 1) periodBadge = "YESTERDAY";
        else if (selectedFilterIndex == 2) periodBadge = "THIS MONTH";
        else if (selectedFilterIndex == 3) periodBadge = (customSelectedDate != null ? customSelectedDate : "CUSTOM DATE");

        if (!"all".equalsIgnoreCase(selectedBankFilter)) {
            periodBadge += " • " + VoiceEngine.getChannelVoiceName(selectedBankFilter).toUpperCase();
        }

        tvPeriodTag.setText(periodBadge);
        tvDateRangeLabel.setText(label);

        DatabaseHelper db = DatabaseHelper.getInstance(this);

        // 1. Overall Stats for Selected Bank (or Combined)
        DatabaseHelper.KhataStats totalStats = db.getStats(startDate, endDate, selectedBankFilter);
        tvNetBalance.setText("Rs. " + currencyFmt.format(totalStats.netBalance));
        tvTotalInflowSummary.setText("In: Rs. " + intCurrencyFmt.format(totalStats.totalInflow) + " (" + totalStats.inflowCount + ")");
        tvTotalOutflowSummary.setText("Out: Rs. " + intCurrencyFmt.format(totalStats.totalOutflow) + " (" + totalStats.outflowCount + ")");

        // 2. Render Horizontal Scrollable Account Ledger Cards for ALL Banks & Wallets
        renderAccountLedgerCards(db, startDate, endDate);

        // 3. Live Transactions Feed for Selected Bank (or all)
        loadedTransactions = db.getTransactions(startDate, endDate, selectedBankFilter);
        renderTransactionsList();
    }

    private void renderAccountLedgerCards(DatabaseHelper db, String startDate, String endDate) {
        if (llAccountLedgersContainer == null) return;
        llAccountLedgersContainer.removeAllViews();

        float density = getResources().getDisplayMetrics().density;
        int cardWidth = (int) (164 * density);
        int pad = (int) (13 * density);
        int marginEnd = (int) (10 * density);
        int iconSize = (int) (24 * density);

        for (int i = 0; i < allBankOptions.size(); i++) {
            BankOption opt = allBankOptions.get(i);
            if ("all".equalsIgnoreCase(opt.key)) continue;

            DatabaseHelper.KhataStats bStats = db.getStats(startDate, endDate, opt.key);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            if ("jazzcash".equalsIgnoreCase(opt.key)) {
                card.setBackgroundResource(R.drawable.card_jazzcash_white);
            } else if ("easypaisa".equalsIgnoreCase(opt.key)) {
                card.setBackgroundResource(R.drawable.card_easypaisa_white);
            } else {
                card.setBackgroundResource(R.drawable.card_white);
            }
            card.setPadding(pad, pad, pad, pad);
            card.setElevation(2 * density);

            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(cardWidth, LinearLayout.LayoutParams.WRAP_CONTENT);
            cardParams.setMarginEnd(marginEnd);
            card.setLayoutParams(cardParams);

            // Header row: Real Bank Logo + Bank Name
            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(android.view.Gravity.CENTER_VERTICAL);

            ImageView ivIcon = new ImageView(this);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(iconSize, iconSize);
            iconParams.setMarginEnd((int) (6 * density));
            ivIcon.setLayoutParams(iconParams);
            ivIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ivIcon.setImageResource(opt.iconResId);
            header.addView(ivIcon);

            TextView tvTitle = new TextView(this);
            tvTitle.setText(opt.label);
            tvTitle.setTextColor(Color.parseColor("#0F172A"));
            tvTitle.setTextSize(11.5f);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            tvTitle.setSingleLine(true);
            tvTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            header.addView(tvTitle);

            card.addView(header);

            // Net Balance
            TextView tvBal = new TextView(this);
            tvBal.setText("Rs. " + currencyFmt.format(bStats.netBalance));
            tvBal.setTextColor(Color.parseColor("#0F172A"));
            tvBal.setTextSize(15.5f);
            tvBal.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams balParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            balParams.topMargin = (int) (8 * density);
            tvBal.setLayoutParams(balParams);
            card.addView(tvBal);

            // Inflow
            TextView tvIn = new TextView(this);
            tvIn.setText("In: Rs. " + intCurrencyFmt.format(bStats.totalInflow));
            tvIn.setTextColor(Color.parseColor("#059669"));
            tvIn.setTextSize(10.5f);
            tvIn.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams inParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            inParams.topMargin = (int) (4 * density);
            tvIn.setLayoutParams(inParams);
            card.addView(tvIn);

            // Outflow
            TextView tvOut = new TextView(this);
            tvOut.setText("Out: Rs. " + intCurrencyFmt.format(bStats.totalOutflow));
            tvOut.setTextColor(Color.parseColor("#E11D48"));
            tvOut.setTextSize(10.5f);
            card.addView(tvOut);

            // Tap card to filter transactions by that bank
            final int spinnerIndex = i;
            card.setOnClickListener(v -> {
                if (spinnerBankFilter != null) {
                    spinnerBankFilter.setSelection(spinnerIndex);
                }
            });

            llAccountLedgersContainer.addView(card);
        }
    }

    private void renderTransactionsList() {
        if (llTransactionsList == null) return;
        llTransactionsList.removeAllViews();

        List<DatabaseHelper.TransactionItem> filtered = new ArrayList<>();
        String query = currentSearchQuery.trim().toLowerCase();

        for (DatabaseHelper.TransactionItem tx : loadedTransactions) {
            if (query.isEmpty()) {
                filtered.add(tx);
            } else {
                String amtStr = String.valueOf((long) tx.amount);
                String amtFmt = currencyFmt.format(tx.amount).toLowerCase();
                String channel = tx.channel != null ? tx.channel.toLowerCase() : "";
                String tid = tx.trxId != null ? tx.trxId.toLowerCase() : "";
                String sender = tx.sender != null ? tx.sender.toLowerCase() : "";
                String recipient = tx.recipient != null ? tx.recipient.toLowerCase() : "";
                String purpose = tx.purpose != null ? tx.purpose.toLowerCase() : "";

                if (amtStr.contains(query) ||
                    amtFmt.contains(query) ||
                    channel.contains(query) ||
                    tid.contains(query) ||
                    sender.contains(query) ||
                    recipient.contains(query) ||
                    purpose.contains(query)) {
                    filtered.add(tx);
                }
            }
        }

        if (filtered.isEmpty()) {
            llEmptyState.setVisibility(View.VISIBLE);
        } else {
            llEmptyState.setVisibility(View.GONE);
            LayoutInflater inflater = LayoutInflater.from(this);

            for (DatabaseHelper.TransactionItem tx : filtered) {
                View itemView = inflater.inflate(R.layout.item_transaction, llTransactionsList, false);

                ImageView ivTxBankIcon = itemView.findViewById(R.id.ivTxBankIcon);
                TextView tvTxChannel = itemView.findViewById(R.id.tvTxChannel);
                TextView tvTxAmount = itemView.findViewById(R.id.tvTxAmount);
                TextView tvTxParty = itemView.findViewById(R.id.tvTxParty);
                TextView tvTxPurpose = itemView.findViewById(R.id.tvTxPurpose);
                TextView tvTxId = itemView.findViewById(R.id.tvTxId);
                TextView tvTxTime = itemView.findViewById(R.id.tvTxTime);

                // Channel Badge Styling
                String effectiveChannel = tx.channel;
                if (effectiveChannel == null || "bank".equalsIgnoreCase(effectiveChannel)) {
                    String found = PaymentProcessor.detectMentionedBank(tx.purpose + " " + tx.recipient + " " + tx.sender);
                    if (found != null) {
                        effectiveChannel = found;
                    }
                }
                ChannelMeta meta = getChannelMeta(effectiveChannel);
                tvTxChannel.setText(meta.displayName);
                tvTxChannel.setBackgroundColor(meta.color);
                if (ivTxBankIcon != null) {
                    ivTxBankIcon.setImageResource(getBankLogoRes(effectiveChannel));
                }

                // Amount & Inflow/Outflow styling
                boolean isInflow = "inflow".equalsIgnoreCase(tx.type);
                if (isInflow) {
                    tvTxAmount.setText("+ Rs. " + currencyFmt.format(tx.amount));
                    tvTxAmount.setTextColor(Color.parseColor("#059669"));
                    tvTxParty.setText("From: " + (tx.sender != null && !tx.sender.isEmpty() ? tx.sender : "Customer"));
                } else {
                    tvTxAmount.setText("- Rs. " + currencyFmt.format(tx.amount));
                    tvTxAmount.setTextColor(Color.parseColor("#E11D48"));
                    tvTxParty.setText("Sent To: " + (tx.recipient != null && !tx.recipient.isEmpty() ? tx.recipient : "Recipient"));
                }

                tvTxPurpose.setText(tx.purpose != null && !tx.purpose.isEmpty() ? tx.purpose : "Payment");
                String displayTid = tx.trxId != null ? tx.trxId : "N/A";
                if (displayTid.contains("_")) {
                    String[] parts = displayTid.split("_");
                    displayTid = parts[parts.length - 1];
                }
                tvTxId.setText("TID: " + displayTid);
                tvTxTime.setText(tx.createdAt != null ? tx.createdAt : "");

                llTransactionsList.addView(itemView);
            }
        }
    }

    private String[] computeDateRange(int filterIndex) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        Calendar cal = Calendar.getInstance();

        String start;
        String end;
        String label;

        switch (filterIndex) {
            case 1: // Yesterday
                cal.add(Calendar.DAY_OF_YEAR, -1);
                String yest = sdf.format(cal.getTime());
                start = yest + " 00:00:00";
                end = yest + " 23:59:59";
                label = "Yesterday (" + yest + ")";
                break;

            case 2: // This Month
                cal.set(Calendar.DAY_OF_MONTH, 1);
                String monthStart = sdf.format(cal.getTime());
                cal = Calendar.getInstance();
                String todayEnd = sdf.format(cal.getTime());
                start = monthStart + " 00:00:00";
                end = todayEnd + " 23:59:59";
                label = "This Month (" + new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(new Date()) + ")";
                break;

            case 3: // Custom Date from Calendar
                if (customSelectedDate != null) {
                    start = customSelectedDate + " 00:00:00";
                    end = customSelectedDate + " 23:59:59";
                    label = "Date: " + customSelectedDate;
                } else {
                    String today = sdf.format(cal.getTime());
                    start = today + " 00:00:00";
                    end = today + " 23:59:59";
                    label = "Today (" + today + ")";
                }
                break;

            case 0: // Today
            default:
                String today = sdf.format(cal.getTime());
                start = today + " 00:00:00";
                end = today + " 23:59:59";
                label = "Today (" + today + ")";
                break;
        }

        return new String[]{start, end, label};
    }

    private void shareReportViaWhatsApp() {
        String[] dateRange = computeDateRange(selectedFilterIndex);
        DatabaseHelper db = DatabaseHelper.getInstance(this);

        DatabaseHelper.KhataStats currentStats = db.getStats(dateRange[0], dateRange[1], selectedBankFilter);
        String channelTitle = VoiceEngine.getChannelVoiceName(selectedBankFilter);
        if ("all".equalsIgnoreCase(selectedBankFilter)) {
            channelTitle = "All Banks & Wallets";
        }

        DatabaseHelper.KhataStats jazzStats = db.getStats(dateRange[0], dateRange[1], "jazzcash");
        DatabaseHelper.KhataStats easyStats = db.getStats(dateRange[0], dateRange[1], "easypaisa");

        String report = "📊 *PayVox - Khata Summary Report*\n"
                + "📅 *Period:* " + dateRange[2] + "\n"
                + "🏦 *Account/Bank:* " + channelTitle + "\n"
                + "------------------------------------\n"
                + "⭐ *SELECTED NET BALANCE: Rs. " + currencyFmt.format(currentStats.netBalance) + "*\n"
                + "   ↓ Total Inflow: Rs. " + currencyFmt.format(currentStats.totalInflow) + " (" + currentStats.inflowCount + " txns)\n"
                + "   ↑ Total Outflow: Rs. " + currencyFmt.format(currentStats.totalOutflow) + " (" + currentStats.outflowCount + " txns)\n"
                + "------------------------------------\n"
                + "🔴 *JazzCash:* Rs. " + currencyFmt.format(jazzStats.netBalance) + "\n"
                + "🟢 *Easypaisa:* Rs. " + currencyFmt.format(easyStats.netBalance) + "\n"
                + "------------------------------------\n"
                + "⚡ Generated by PayVox Smart Soundbox & Multi-Bank Khata";

        Intent sendIntent = new Intent();
        sendIntent.setAction(Intent.ACTION_SEND);
        sendIntent.putExtra(Intent.EXTRA_TEXT, report);
        sendIntent.setType("text/plain");
        sendIntent.setPackage("com.whatsapp");

        try {
            startActivity(sendIntent);
        } catch (Exception e) {
            Intent chooser = Intent.createChooser(sendIntent, "Share Khata Report via");
            startActivity(chooser);
        }
    }

    private void handleDownloadPdf() {
        String[] dateRange = computeDateRange(selectedFilterIndex);
        String startDate = dateRange[0];
        String endDate = dateRange[1];
        String label = dateRange[2];

        String periodBadge = "TODAY";
        if (selectedFilterIndex == 1) periodBadge = "YESTERDAY";
        else if (selectedFilterIndex == 2) periodBadge = "THIS MONTH";
        else if (selectedFilterIndex == 3) periodBadge = (customSelectedDate != null ? customSelectedDate : "CUSTOM DATE");

        DatabaseHelper db = DatabaseHelper.getInstance(this);
        DatabaseHelper.KhataStats stats = db.getStats(startDate, endDate, selectedBankFilter);
        List<DatabaseHelper.TransactionItem> txList = db.getTransactions(startDate, endDate, selectedBankFilter);

        if (txList.isEmpty()) {
            Toast.makeText(this, "No transactions found to export for this period.", Toast.LENGTH_SHORT).show();
            return;
        }

        String bankName = "All Banks & Wallets";
        if (!"all".equalsIgnoreCase(selectedBankFilter)) {
            bankName = VoiceEngine.getChannelVoiceName(selectedBankFilter);
        }

        try {
            File pdf = PdfStatementGenerator.generateStatement(this, periodBadge, label, bankName, stats, txList);
            Toast.makeText(this, "PDF Statement generated!", Toast.LENGTH_SHORT).show();
            PdfStatementGenerator.openPdf(this, pdf);
        } catch (Exception e) {
            Toast.makeText(this, "Failed to create PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void redirectToActivation() {
        Intent intent = new Intent(this, ActivationActivity.class);
        startActivity(intent);
        finish();
    }
}

package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import androidx.annotation.NonNull;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.AccountChangeListener;

import java.util.HashMap;
import java.util.Map;

public class AccountsData implements AccountChangeListener {
    private static final String ACCOUNTS_DATA = "accounts_data";
    @SuppressLint("StaticFieldLeak")
    private static AccountsData sInstance;
    private final Context mContext;
    private final AppPrefs mAppPrefs;
    private boolean mIsSelectAccountOnBootEnabled;
    private String acceptedOwner;
    private long generation;
    private final Accounts accounts;

    interface Accounts {
        Account selected();
        java.util.List<Account> all();
    }
    private final Map<String, PasswordItem> mPasswords = new HashMap<>();

    private final Map<String, PasswordItem> locks = new HashMap<>();

    private static class PasswordItem {
        public String accountName;
        public String password;

        public PasswordItem(String accountName, String password) {
            this.accountName = accountName;
            this.password = password;
        }

        public static PasswordItem fromString(String specs) {
            String[] split = Helpers.splitObj(specs);

            if (split == null || split.length != 2) {
                return new PasswordItem(null, null);
            }

            return new PasswordItem(Helpers.parseStr(split[0]), Helpers.parseStr(split[1]));
        }

        @NonNull
        @Override
        public String toString() {
            return Helpers.mergeObj(accountName, password);
        }
    }

    private AccountsData(Context context) {
        this(context,new Accounts() {
            public Account selected() { return MediaServiceManager.instance().getSelectedAccount(); }
            public java.util.List<Account> all() {
                java.util.List<Account> result = new java.util.ArrayList<>();
                MediaServiceManager.instance().loadAccounts(list -> { if (list!=null) result.addAll(list); });
                return result;
            }
        });
        MediaServiceManager.instance().addAccountListener(this);
    }

    AccountsData(Context context,Accounts accounts) {
        this.accounts = accounts;
        mContext = context;
        mAppPrefs = AppPrefs.instance(mContext);
        restoreState();
    }

    public static AccountsData instance(Context context) {
        if (sInstance == null) {
            sInstance = new AccountsData(context.getApplicationContext());
        }

        return sInstance;
    }

    public void selectAccountOnBoot(boolean select) {
        mIsSelectAccountOnBootEnabled = select;
        persistState();
    }

    public boolean isSelectAccountOnBootEnabled() {
        return mIsSelectAccountOnBootEnabled;
    }

    public enum Operation { CREATE, UNLOCK, REMOVE }

    public synchronized PasswordRequest request(Operation operation) {
        Account selected = accounts.selected();
        String owner = ProfileLock.owner(selected);
        if (owner == null || operation == null) return null;
        PasswordItem lock = locks.get(owner);
        PasswordItem legacy = mPasswords.get(selected.getName());
        boolean protectedAccount = lock != null || legacy != null && legacy.password != null;
        if ((operation == Operation.CREATE) == protectedAccount) return null;
        return new PasswordRequest(operation,owner,selected.getName(),lock,legacy);
    }

    /** Snapshot on the UI thread. Only the password derivation runs on a worker. */
    public final class PasswordRequest {
        private final Operation operation;
        private final String owner,name;
        private final PasswordItem lock,legacy;
        private final long version = generation;

        private PasswordRequest(Operation operation,String owner,String name,PasswordItem lock,PasswordItem legacy) {
            this.operation = operation;
            this.owner = owner;
            this.name = name;
            this.lock = lock;
            this.legacy = legacy;
        }

        public boolean current() {
            synchronized (AccountsData.this) {
                Account selected = accounts.selected();
                return version == generation && owner.equals(ProfileLock.owner(selected))
                        && android.text.TextUtils.equals(name,selected.getName());
            }
        }

        public Runnable prepare(String typed) {
            if (typed == null || typed.isEmpty()) return null;
            boolean migrating = operation != Operation.CREATE && lock == null;
            if (migrating && !typed.equals(legacy.password)) return null;
            if (lock != null && !ProfileLock.matches(lock.password,typed)) return null;
            String verifier = migrating || operation == Operation.CREATE ? ProfileLock.encode(typed) : null;
            return () -> {
                synchronized (AccountsData.this) {
                    if (!current()) return;
                    if (migrating) {
                        // Each matching legacy profile previously required this same password.
                        // Preserve any stronger existing per-owner choice.
                        for (Account other : accounts.all()) {
                            if (other == null || !android.text.TextUtils.equals(name,other.getName())) continue;
                            String key = ProfileLock.owner(other);
                            if (!locks.containsKey(key)) locks.put(key,new PasswordItem(key,verifier));
                        }
                        mPasswords.remove(name);
                    }
                    if (operation == Operation.REMOVE) locks.remove(owner);
                    else if (verifier != null) locks.put(owner,new PasswordItem(owner,verifier));
                    acceptedOwner = operation == Operation.REMOVE ? null : owner;
                    generation++;
                    if (operation != Operation.UNLOCK || migrating) persistState();
                }
            };
        }
    }

    public synchronized boolean hasAccountPassword() {
        Account selected = accounts.selected();
        if (selected == null) return false;
        PasswordItem legacy = mPasswords.get(selected.getName());
        return locks.containsKey(ProfileLock.owner(selected)) || legacy != null && legacy.password != null;
    }

    public synchronized boolean isPasswordAccepted() {
        return acceptedOwner != null && acceptedOwner.equals(ProfileLock.owner(accounts.selected())) || !hasAccountPassword();
    }

    public synchronized void resetPasswordAcceptance() {
        generation++;
        acceptedOwner = null;
    }

    private void restoreState() {
        String data = mAppPrefs.getData(ACCOUNTS_DATA);

        String[] split = Helpers.splitData(data);

        mIsSelectAccountOnBootEnabled = Helpers.parseBoolean(split, 0, false);
        // mIsAccountProtectedWithPassword
        // mAccountPassword
        String[] passwords = Helpers.parseArray(split, 3);

        String[] verifiers = Helpers.parseArray(split, 4);
        if (verifiers != null) for (String value : verifiers) {
            PasswordItem item = PasswordItem.fromString(value);
            if (item.accountName != null) locks.put(item.accountName,item);
        }

        if (passwords != null) {
            for (String passwordSpec : passwords) {
                PasswordItem item = PasswordItem.fromString(passwordSpec);
                mPasswords.put(item.accountName, item);
            }
        }
    }

    private void persistState() {
        mAppPrefs.setData(ACCOUNTS_DATA, Helpers.mergeData(
                mIsSelectAccountOnBootEnabled, null, null, Helpers.mergeArray(mPasswords.values().toArray()), Helpers.mergeArray(locks.values().toArray())
        ));
    }

    @Override
    public void onAccountChanged(Account account) {
        resetPasswordAcceptance();
    }
}

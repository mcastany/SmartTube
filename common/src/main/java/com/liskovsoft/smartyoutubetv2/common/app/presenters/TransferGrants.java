package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.*;
import android.net.Uri;
import java.util.*;

/** Imports and exports can overlap or restart. Only release permissions we acquired. */
final class TransferGrants {
    static synchronized void acquire(Context context, Uri tree, String token, int flags) {
        ContentResolver resolver=context.getContentResolver();
        int missing=flags;
        for(UriPermission permission:resolver.getPersistedUriPermissions()){
            if(!tree.equals(permission.getUri()))continue;
            if(permission.isReadPermission())missing &= ~Intent.FLAG_GRANT_READ_URI_PERMISSION;
            if(permission.isWritePermission())missing &= ~Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        }
        if(missing!=0)resolver.takePersistableUriPermission(tree,missing);
        retain(context,tree,token,missing);
    }

    private static SharedPreferences state(Context context){
        return context.getSharedPreferences("transfer-grants",0);
    }

    static synchronized void retain(Context context,Uri tree,String token,int acquired){
        SharedPreferences prefs=state(context);
        String key=tree.toString();
        Set<String> users=new HashSet<>(prefs.getStringSet(key,Collections.emptySet()));
        users.add(token);
        prefs.edit().putStringSet(key,users).putInt("flags."+key,prefs.getInt("flags."+key,0)|acquired).commit();
    }

    static synchronized int release(Context context,Uri tree,String token,int legacy){
        SharedPreferences prefs=state(context);
        String key=tree.toString();
        Set<String> users=new HashSet<>(prefs.getStringSet(key,Collections.emptySet()));
        users.remove(token);
        int flags=prefs.getInt("flags."+key,0)|legacy;
        if(!users.isEmpty()){
            prefs.edit().putStringSet(key,users).putInt("flags."+key,flags).commit();
            return 0;
        }
        if(flags!=0)try{
            context.getContentResolver().releasePersistableUriPermission(tree,flags);
        }catch(SecurityException revoked){ /* The provider already revoked this grant. */ }
        prefs.edit().remove(key).remove("flags."+key).commit();
        return flags;
    }
}

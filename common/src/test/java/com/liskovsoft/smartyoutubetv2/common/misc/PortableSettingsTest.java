package com.liskovsoft.smartyoutubetv2.common.misc;

import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import java.io.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk=28)
public class PortableSettingsTest {
    @Test public void cloudRoundTripPreservesLocalCredentials() throws Exception {
        File root = java.nio.file.Files.createTempDirectory("portable").toFile();
        File source = new File(root,"source/files/app_prefs");
        File target = new File(root,"target/app_prefs");
        assertTrue(source.mkdirs());
        assertTrue(target.mkdirs());
        java.nio.file.Files.write(new File(source,"sidebar_data").toPath(),"layout".getBytes());
        java.nio.file.Files.write(new File(source,"accounts_data").toPath(),"old".getBytes());
        File account = new File(target,"accounts_data");
        java.nio.file.Files.write(account.toPath(),"current".getBytes());
        File archive = new File(root,"test.zip");
        assertTrue(ZipHelper.zipFolder(new File(root,"source"),archive,null));
        PortableSettings.restoreCloud(new FileInputStream(archive),root,target.getParentFile());
        assertEquals("current",new String(java.nio.file.Files.readAllBytes(account.toPath())));
        assertEquals("layout",new String(java.nio.file.Files.readAllBytes(new File(target,"sidebar_data").toPath())));
        com.liskovsoft.sharedutils.helpers.FileHelpers.delete(root);
    }

    @Test public void onlyConfiguredPasswordIsAccepted() {
        assertTrue(Utils.passwordMatch(null,null));
        assertTrue(Utils.passwordMatch("Abc","Abc"));
        assertFalse(Utils.passwordMatch("Abc","abc"));
        assertFalse(Utils.passwordMatch("Abc",null));
    }

    @Test public void excludesLoginAndAccountFiles() {
        assertTrue(PortableSettings.allowed("user_video_player_data"));
        assertTrue(PortableSettings.allowed("tablet_guest_tablet_local_playlists"));
        assertFalse(PortableSettings.allowed("accounts_data"));
        assertFalse(PortableSettings.allowed("../main_ui_data2"));
        assertFalse(PortableSettings.allowed("device_link_data"));
    }

    @Test public void keepsDestinationLocks() {
        String[] parts = new String[43];
        java.util.Arrays.fill(parts,"null");
        parts[6] = "prefs";
        parts[33] = "lock1";
        parts[41] = "lock2";
        String original = String.join("%OB%",parts);
        String portable = PortableSettings.general(original,null);
        assertFalse(portable.contains("lock"));
        assertTrue(portable.contains("prefs"));
        assertEquals(original,PortableSettings.general(portable,original));
    }

    @Test public void rejectsUnexpectedBackupLayout() throws Exception {
        File archive = File.createTempFile("settings",".zip");
        try {
            for (String name : new String[]{"data/app/Backup/files/app_prefs/general_data","other/file"}) {
                try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
                    zip.putNextEntry(new ZipEntry(name));
                    zip.write(1);
                }
                try {
                    ZipHelper2.validate(archive);
                    assertTrue(name.startsWith("data/"));
                } catch (IllegalArgumentException ex) { assertEquals("other/file",name); }
            }
        } finally { archive.delete(); }
    }
}

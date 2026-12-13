/*
 * Vendored from L-JINBIN/MTDataFilesProvider. Invisible, exported activity MT
 * starts to bring the patched app's process up when the user opens its local
 * storage while the app is not running; the provider can only read the data
 * directory from inside that process.
 */
package bin.mt.file.content;

import android.app.Activity;
import android.os.Bundle;

public class MTDataFilesWakeUpActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        finish();
    }

}

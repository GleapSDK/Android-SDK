package gleap.io.gleap_android_sdk;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.view.View;

import org.json.JSONObject;

import io.gleap.Gleap;
import io.gleap.GleapSessionProperties;

public class IdentifyUser extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_identify_user);

        //Gleap.getInstance().showFeedbackButton(true);

        findViewById(R.id.bck_btn_identify).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                finish();
            }
        });

        findViewById(R.id.btn_identify).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Gleap.getInstance().identifyContact(String.valueOf(Math.floor(Math.random() * 100)));
            }
        });

        findViewById(R.id.btn_identify2).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                GleapSessionProperties gleapSessionProperties = new GleapSessionProperties("12", "Test User", "test@email.com");
                JSONObject jsonObject = new JSONObject();
                try{
                    jsonObject.put("customProperty", 1337);
                    jsonObject.put("customStringProperty","STRING PROPERTY");
                } catch (Exception custom) {
                    custom.printStackTrace();
                }
                gleapSessionProperties.setAvatar("https://picsum.photos/354/354");
                gleapSessionProperties.setCustomData(jsonObject);
                gleapSessionProperties.setCompanyId("COM12");
                gleapSessionProperties.setCompanyName("COMAAAAAA");
                gleapSessionProperties.setPlan("asdfasdfs");
                gleapSessionProperties.setSla(100);
                Gleap.getInstance().identifyContact("1338", gleapSessionProperties);
            }
        });

        findViewById(R.id.btn_identify22).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                GleapSessionProperties gleapSessionProperties = new GleapSessionProperties("12", "Test User", "test@email.com");
                JSONObject jsonObject = new JSONObject();
                try{
                    jsonObject.put("customProperty", 1337);
                    jsonObject.put("customStringProperty2","STRING PROPERTY");
                }catch (Exception custom) {
                    custom.printStackTrace();
                }
                gleapSessionProperties.setCustomData(jsonObject);
                gleapSessionProperties.setCompanyId("COM12");
                gleapSessionProperties.setCompanyName("COMAAAAAA");
                gleapSessionProperties.setPlan("asdfasdfs");
                Gleap.getInstance().updateContact(gleapSessionProperties);
            }
        });

        findViewById(R.id.btn_identify3).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                // Sign the user in with an identity token: an HS256 JWT your backend signs with an
                // identity key (Settings → Security → Customer identity → Identity keys). Call it
                // after login and on every app start of a logged-in user.
                String token = "TOKEN_FROM_YOUR_BACKEND"; // placeholder: the identity token from your backend
                Gleap.getInstance().setUserJwt(token);
            }
        });

        findViewById(R.id.btn_identify_error).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                GleapSessionProperties gleapSessionProperties = new GleapSessionProperties(null, null, null);
                Gleap.getInstance().identifyContact(null, gleapSessionProperties);
            }
        });

        findViewById(R.id.btn_identify_value).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                GleapSessionProperties gleapSessionProperties = new GleapSessionProperties("13", "VALUE boy", "test@email.com");
                gleapSessionProperties.setValue(20);
                gleapSessionProperties.setPhone("+436502425552");
                Gleap.getInstance().identifyContact("13", gleapSessionProperties);
            }
        });


        findViewById(R.id.btn_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Gleap.getInstance().clearIdentity();
            }
        });

        findViewById(R.id.btn_send).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Gleap.getInstance().sendSilentCrashReport("Gleap Identity Check" + (int)Math.floor(Math.random() * 1000) , Gleap.SEVERITY.LOW);
            }
        });
    }
}
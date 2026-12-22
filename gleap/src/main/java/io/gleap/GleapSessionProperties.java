package io.gleap;

import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;

public class GleapSessionProperties {
    private String userId;
    private String name;
    private String email;
    private String hash;
    private double value;
    private String avatar;
    private String phone;
    private String plan;
    private String companyId;
    private String companyName;
    private double sla;
    private JSONObject customData;
    // setUserJwt: the token is the whole identify; only the user id and the token are compared.
    boolean jwtOnly;
    // The identify was already retried with a token from the JWT provider (token_expired).
    boolean jwtRetried;
    // The token's expiry was checked (and the provider asked) for this send.
    boolean jwtFreshnessChecked;
    // The identify was already sent again on a fresh visitor session (identity_mismatch).
    boolean identityMismatchRetried;
    // Sent unchanged only to get the grant of a session the server already identified (a
    // project that switched to Signed): a refusal keeps that session.
    boolean signedGrantOnly;

    /**
     * Create a gleap user. This can be used to identify the user.
     */
    public GleapSessionProperties() {
    }

    /**
     * Create a gleap user. This can be used to identify the user.
     * @param userId id of the user
     */
    public GleapSessionProperties(String userId) {
        this.userId = userId;
    }

    /**
     * Create a gleap user. This can be used to identify the user.
     * @param name Name of the user
     * @param email Email of the user
     */
    public GleapSessionProperties(String name, String email) {
        this.name = name;
        this.email = email;
    }

    public GleapSessionProperties(String userId, String name, String email) {
        this.userId = userId;
        this.name = name;
        this.email = email;
    }

    /**
     * Create a gleap user with a user hash. The user hash is kept for older integrations, which
     * keep working; to sign users in, use {@link Gleap#setUserJwt(String)}. See
     * https://docs.gleap.ai/en/articles/16752008-upgrade-to-identity-tokens
     *
     * @param userId id of the user
     * @param name   name of the user
     * @param email  email of the user
     * @param hash   the user hash of older integrations
     */
    public GleapSessionProperties(String userId, String name, String email, String hash) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.hash = hash;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getHash() {
        return hash;
    }

    public void setHash(String hash) {
        this.hash = hash;
    }

    public double getValue() {
        return value;
    }

    public void setValue(double value) {
        this.value = value;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getPlan() {
        return plan;
    }

    public void setPlan(String plan) {
        this.plan = plan;
    }

    public String getCompanyId() {
        return companyId;
    }

    public void setCompanyId(String companyId) {
        this.companyId = companyId;
    }

    public double getSla() {
        return sla;
    }

    public void setSla(double sla) {
        this.sla = sla;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public JSONObject getCustomData() {
        return customData;
    }

    public void setCustomData(JSONObject customData) {
        this.customData = customData;
    }

    /**
     * A copy (in memory, for a resend) with {@code token} as user hash and its user id; the
     * retry and freshness marks are not copied.
     */
    GleapSessionProperties withUserJwt(String token) {
        GleapSessionProperties copy = new GleapSessionProperties();
        copy.userId = userId;
        copy.name = name;
        copy.email = email;
        copy.hash = hash;
        copy.value = value;
        copy.avatar = avatar;
        copy.phone = phone;
        copy.plan = plan;
        copy.companyId = companyId;
        copy.companyName = companyName;
        copy.sla = sla;
        copy.customData = customData;
        copy.jwtOnly = jwtOnly;
        if (token != null) {
            copy.hash = token;
            String tokenUserId = GleapUserJwt.userIdOf(token);
            if (tokenUserId != null) {
                copy.userId = tokenUserId;
            }
        }
        return copy;
    }

    public JSONObject getJSONPayload() {
        JSONObject jsonObject = new JSONObject();

        try {
            if (this.getEmail() != null && !this.getEmail().isEmpty()) {
                jsonObject.put("email", this.getEmail());
            }
            if (this.getName() != null && !this.getName().isEmpty()) {
                jsonObject.put("name", this.getName());
            }
            if (this.getUserId() != null && !this.getUserId().isEmpty()) {
                jsonObject.put("userId", this.getUserId());
            }
            if (this.getHash() != null && !this.getHash().isEmpty()) {
                jsonObject.put("userHash", this.getHash());
            }
            if (this.getValue() != 0) {
                jsonObject.put("value", this.getValue());
            }
            if (this.getSla() != 0) {
                jsonObject.put("sla", this.getSla());
            }
            if (this.getPhone() != null && !this.getPhone().isEmpty()) {
                jsonObject.put("phone", this.getPhone());
            }
            if (this.getPlan() != null && !this.getPlan().isEmpty()) {
                jsonObject.put("plan", this.getPlan());
            }
            if (this.getCompanyName() != null && !this.getCompanyName().isEmpty()) {
                jsonObject.put("companyName", this.getCompanyName());
            }
            if (this.getAvatar() != null && !this.getAvatar().isEmpty()) {
                jsonObject.put("avatar", this.getAvatar());
            }
            if (this.getCompanyId() != null && !this.getCompanyId().isEmpty()) {
                jsonObject.put("companyId", this.getCompanyId());
            }

            // Merge with custom data - flat.
            JSONObject customData = this.getCustomData();
            if (customData != null && customData.length() > 0) {
                jsonObject = JsonUtil.mergeJSONObjects(jsonObject, customData);
            }

            // Append language.
            jsonObject.put("lang", GleapConfig.getInstance().getLanguage());
        } catch (Exception ex) {

        }

        return jsonObject;
    }

    public static GleapSessionProperties fromJSONObject(JSONObject result) {
        if (result == null) {
            return null;
        }

        GleapSessionProperties gleapSessionProperties = new GleapSessionProperties();

        // isNull: org.json hands a JSON null out as the text "null", and a guest must not get that as user id.
        try {
            if (!result.isNull("userId")) {
                gleapSessionProperties.setUserId(result.getString("userId"));
            }

            if (!result.isNull("name")) {
                gleapSessionProperties.setName(result.getString("name"));
            }

            if (!result.isNull("email")) {
                gleapSessionProperties.setEmail(result.getString("email"));
            }

            if (!result.isNull("value")) {
                gleapSessionProperties.setValue(result.getDouble("value"));
            }

            // The widget skips a survey's phone question for an identified contact with a phone.
            if (!result.isNull("phone")) {
                gleapSessionProperties.setPhone(result.getString("phone"));
            }

            if (!result.isNull("companyName")) {
                gleapSessionProperties.setCompanyName(result.getString("companyName"));
            }

            if (!result.isNull("avatar")) {
                gleapSessionProperties.setAvatar(result.getString("avatar"));
            }

            if (!result.isNull("sla")) {
                gleapSessionProperties.setSla(result.getDouble("sla"));
            }

            if (!result.isNull("companyId")) {
                gleapSessionProperties.setCompanyId(result.getString("companyId"));
            }

            if (!result.isNull("plan")) {
                gleapSessionProperties.setPlan(result.getString("plan"));
            }

            if (!result.isNull("customData")) {
                JSONObject customData = result.getJSONObject("customData");
                customData.remove("lang");
                gleapSessionProperties.setCustomData(result.getJSONObject("customData"));
            }
        } catch (JSONException error) {
            GleapLog.w("Could not read every session field", error);
        }

        return gleapSessionProperties;
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        GleapSessionProperties other = (GleapSessionProperties) obj;

        if (other == null) {
            return false;
        }

        if (this.userId == null || !this.userId.equals(other.userId)) {
            return false;
        }

        // An identity token (JWT) is part of the identify: a token that says something new (another
        // claim or key) is sent again even when nothing else changed. Compared by what it says, so
        // a token re-minted per app start for the same user and data is not sent again. (A legacy
        // hash is not compared, as before.)
        if (GleapUserJwt.isUserJwt(other.getHash())) {
            String otherFingerprint = GleapUserJwt.identityFingerprint(other.getHash());
            if (otherFingerprint == null || !otherFingerprint.equals(GleapUserJwt.identityFingerprint(this.getHash()))) {
                return false;
            }
        }

        // setUserJwt sends no contact fields: the user id and the token are all there is.
        if (other.jwtOnly) {
            return true;
        }

        if (this.getName() != null && other.getName() != null && !this.getName().equals(other.getName())) {
            return false;
        }

        if (this.getEmail() != null && other.getEmail() != null && !this.getEmail().equals(other.getEmail())) {
            return false;
        }

        if (this.getPhone() != null && other.getPhone() != null) {
            if (!this.getPhone().equals(other.getPhone())) {
                return false;
            }
        }

        if (this.getPlan() != null && other.getPlan() != null) {
            if (!this.getPlan().equals(other.getPlan())) {
                return false;
            }
        }

        if (this.getCompanyName() != null && other.getCompanyName() != null) {
            if (!this.getCompanyName().equals(other.getCompanyName())) {
                return false;
            }
        }

        if (this.getAvatar() != null && other.getAvatar() != null) {
            if (!this.getAvatar().equals(other.getAvatar())) {
                return false;
            }
        }

        if (this.getCompanyId() != null && other.getCompanyId() != null) {
            if (!this.getCompanyId().equals(other.getCompanyId())) {
                return false;
            }
        }

        if (this.getValue() != other.getValue()) {
            return false;
        }

        if (this.getSla() != other.getSla()) {
            return false;
        }

        JSONObject customData = this.getCustomData();
        JSONObject otherUserData = other.getCustomData();

        if (customData != null && otherUserData != null) {
            Iterator<String> keys = otherUserData.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (customData.has(key)) {
                    try {
                        Object obj1 = customData.get(key);
                        Object obj2 = otherUserData.get(key);

                        // If both objects are JSONObjects, compare them as JSONObjects
                        if (obj1 instanceof JSONObject && obj2 instanceof JSONObject) {
                            JSONObject json1 = (JSONObject) obj1;
                            JSONObject json2 = (JSONObject) obj2;

                            if (!json1.equals(json2)) {
                                return false;
                            }
                        } else {
                            // Convert both objects to strings for other types
                            String str1 = (obj1 == null) ? "" : obj1.toString();
                            String str2 = (obj2 == null) ? "" : obj2.toString();
                            boolean isEqual = str1.equals(str2);

                            if (!isEqual) {
                                return false;
                            }
                        }
                    } catch (Exception e) {}
                } else {
                    return false;
                }
            }
        }

        if (customData == null && otherUserData != null) {
            return false;
        }

        return true;
    }
}

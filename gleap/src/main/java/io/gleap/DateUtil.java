package io.gleap;

import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

final class DateUtil {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final ThreadLocal<DateFormat> ISO_FORMAT = new ThreadLocal<DateFormat>() {
        @Override
        protected DateFormat initialValue() {
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ENGLISH);
            df.setTimeZone(UTC);
            return df;
        }
    };

    private DateUtil() {
    }

    public static Date stringToDate(String date) throws ParseException {
        return ISO_FORMAT.get().parse(date);
    }

    public static String dateToString(Date date) {
        return ISO_FORMAT.get().format(date);
    }
}

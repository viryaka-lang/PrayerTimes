package com.ptimes.rabat;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The 190 cities of the Ministry of Habous prayer timetable (habous.gov.ma), with the
 * ministry's own city codes, names, and the coordinates and altitudes its times fit.
 * Positions are degrees and minutes north and west; Morocco lies entirely west of Greenwich.
 */
public final class Cities {

    public static final int RABAT = 1;

    public static final class City {
        public final int code;
        public final String name;
        public final String nameAr;
        public final double latitude;
        public final double longitude;
        public final int altitude;

        City(int code, String name, String nameAr, double latitude, double longitude, int altitude) {
            this.code = code;
            this.name = name;
            this.nameAr = nameAr;
            this.latitude = latitude;
            this.longitude = longitude;
            this.altitude = altitude;
        }

        public String name(boolean arabic) {
            return arabic ? nameAr : name;
        }
    }

    private static City c(int code, String name, String nameAr,
                          int latDeg, int latMin, int lngDeg, int lngMin, int altitude) {
        return new City(code, name, nameAr, latDeg + latMin / 60.0, -(lngDeg + lngMin / 60.0), altitude);
    }

    public static final City[] ALL = {
            c(1, "Rabat", "الرباط", 34, 1, 6, 51, 120),
            c(2, "Khemisset", "الخميسات", 33, 50, 6, 5, 460),
            c(3, "Tiflet", "تيفلت", 33, 55, 6, 20, 460),
            c(4, "Rommani", "الرماني", 33, 31, 6, 36, 500),
            c(5, "Oulmes", "والماس", 33, 25, 6, 0, 1260),
            c(6, "Bouznika", "بوزنيقة", 33, 48, 7, 10, 100),
            c(7, "Kenitra", "القنيطرة", 34, 15, 6, 36, 200),
            c(8, "Sidi Kacem", "سيدي قاسم", 34, 13, 5, 43, 450),
            c(9, "Sidi Yahya El Gharb", "سيدي يحيى الغرب", 34, 19, 6, 19, 200),
            c(10, "Sidi Slimane", "سيدي سليمان", 34, 16, 5, 57, 100),
            c(11, "Souk el Arbaa", "سوق أربعاء الغرب", 34, 19, 6, 19, 100),
            c(12, "Arbaoua", "عرباوة", 34, 55, 5, 56, 200),
            c(13, "Moulay Bousselham", "مولاي بوسلهام", 34, 53, 6, 17, 100),
            c(14, "Tangier", "طنجة", 35, 46, 5, 49, 300),
            c(15, "Tetouan", "تطوان", 35, 34, 5, 22, 520),
            c(16, "Larache", "العرائش", 35, 11, 6, 9, 100),
            c(17, "Asilah", "أصيلة", 35, 28, 6, 3, 120),
            c(18, "Chefchaouen", "شفشاون", 35, 10, 5, 16, 1150),
            c(19, "Martil", "مرتيل", 35, 37, 5, 17, 100),
            c(20, "M'diq", "المضيق", 35, 41, 5, 20, 100),
            c(21, "Ksar El Kebir", "القصر الكبير", 35, 0, 5, 55, 150),
            c(22, "Ksar Sghir", "القصر الصغير", 35, 50, 5, 34, 150),
            c(23, "Al Hoceima", "الحسيمة", 35, 15, 3, 56, 200),
            c(24, "Ceuta", "سبتة", 35, 53, 5, 21, 500),
            c(25, "Fnideq", "الفنيدق", 35, 51, 5, 22, 250),
            c(26, "El Jebha", "الجبهة", 35, 12, 4, 40, 250),
            c(27, "Oued Laou", "واد لاو", 35, 26, 5, 6, 100),
            c(28, "Bab Berred", "باب برد", 35, 0, 4, 53, 1230),
            c(29, "Ouezzane", "وزان", 34, 48, 5, 35, 700),
            c(30, "Bouskour", "بوسكور", 34, 42, 3, 36, 400),
            c(31, "Oujda", "وجدة", 34, 41, 1, 56, 730),
            c(32, "Berkane", "بركان", 34, 55, 2, 21, 200),
            c(33, "Figuig", "فكيك", 32, 7, 1, 14, 900),
            c(34, "Bouarfa", "بوعرفة", 32, 32, 1, 58, 900),
            c(35, "Guercif", "كرسيف", 34, 13, 3, 22, 400),
            c(36, "Jerada", "جرادة", 34, 19, 2, 10, 1070),
            c(37, "Ain Chair", "عين الشعير", 32, 12, 2, 31, 900),
            c(38, "Taourirt", "تاوريرت", 34, 25, 2, 53, 1000),
            c(39, "Nador", "الناظور", 35, 11, 2, 56, 200),
            c(40, "Melilla", "مليلية", 35, 18, 2, 58, 100),
            c(41, "Debdou", "دبدو", 34, 0, 3, 1, 1100),
            c(42, "Selouane", "سلوان", 35, 4, 2, 56, 300),
            c(43, "Beni Ensar", "بني أنصار", 35, 16, 2, 55, 200),
            c(44, "Farkhana", "فرخانة", 35, 17, 2, 59, 200),
            c(45, "Talsint", "تالسينت", 32, 32, 3, 26, 1450),
            c(46, "Tendrara", "تندرارة", 33, 3, 2, 0, 1470),
            c(47, "El Aioun Sidi Mellouk", "العيون الشرقية", 34, 35, 2, 30, 620),
            c(48, "Bni Drar", "بني ادرار", 34, 49, 1, 59, 520),
            c(49, "Saidia", "السعيدية", 35, 11, 2, 15, 100),
            c(50, "Ras El Ma", "رأس الماء", 35, 9, 2, 25, 100),
            c(51, "Tafoughalt", "تافوغالت", 34, 48, 2, 24, 890),
            c(52, "Fezouan", "فزوان", 34, 55, 2, 12, 800),
            c(53, "Ahfir", "أحفير", 34, 57, 2, 6, 300),
            c(54, "Zaio", "زايو", 34, 56, 2, 43, 600),
            c(55, "Driouch", "دريوش", 34, 58, 3, 23, 600),
            c(56, "Bni Tadjite", "بني تجيت", 32, 18, 3, 28, 1360),
            c(57, "Bouanane", "بوعنان", 32, 3, 3, 3, 860),
            c(58, "Casablanca", "الدار البيضاء", 33, 34, 7, 40, 200),
            c(59, "Mohammedia", "المحمدية", 33, 42, 7, 24, 100),
            c(60, "Benslimane", "بن سليمان", 33, 37, 7, 8, 300),
            c(61, "Settat", "سطات", 33, 0, 7, 38, 410),
            c(62, "El Gara", "الكارة", 33, 17, 7, 14, 420),
            c(63, "El Borouj", "البروج", 32, 30, 7, 12, 500),
            c(64, "Bin Ahmed", "ابن أحمد", 33, 4, 7, 15, 650),
            c(65, "Berrechid", "برشيد", 33, 16, 7, 35, 250),
            c(66, "El Jadida", "الجديدة", 33, 15, 8, 31, 100),
            c(67, "Azemmour", "أزمور", 33, 17, 8, 21, 150),
            c(68, "Sidi Bennour", "سيدي بنور", 32, 40, 8, 26, 190),
            c(69, "Zemamra", "خميس الزمامرة", 32, 37, 8, 43, 200),
            c(70, "Khenifra", "خنيفرة", 32, 56, 5, 41, 1000),
            c(71, "Moulay Bouazza", "مولاي بوعزة", 33, 14, 6, 12, 900),
            c(72, "Zaouiat Ahansal", "زاوية أحنصال", 31, 50, 6, 7, 2500),
            c(73, "Beni Mellal", "بني ملال", 32, 20, 6, 22, 1200),
            c(74, "Azilal", "أزيلال", 31, 57, 6, 35, 1700),
            c(75, "Fquih Ben Salah", "الفقيه بنصالح", 32, 30, 6, 42, 500),
            c(76, "Demnate", "دمنات", 31, 44, 7, 1, 1700),
            c(77, "El Ksiba", "القصيبة", 32, 34, 6, 3, 1300),
            c(78, "Kasba Tadla", "قصبة تادلة", 32, 36, 6, 17, 540),
            c(79, "Khouribga", "خريبكة", 32, 53, 6, 55, 830),
            c(80, "Oued Zem", "وادي زم", 32, 52, 6, 35, 880),
            c(81, "Fes", "فاس", 34, 4, 5, 1, 450),
            c(82, "Sefrou", "صفرو", 33, 50, 4, 51, 1000),
            c(83, "Moulay Yacoub", "مولاي يعقوب", 34, 5, 5, 11, 400),
            c(84, "Boulemane", "بولمان", 33, 22, 4, 44, 2500),
            c(85, "Missour", "ميسور", 33, 3, 4, 1, 900),
            c(86, "Ribate El Kheir", "رباط الخير", 33, 49, 4, 25, 1500),
            c(87, "El Menzel", "المنزل بني يازغة", 33, 50, 4, 33, 1050),
            c(88, "Imouzzer Kandar", "إموزار كندر", 33, 44, 5, 1, 1520),
            c(89, "Taza", "تازة", 34, 13, 4, 1, 900),
            c(90, "Taounate", "تاونات", 34, 32, 4, 39, 800),
            c(91, "Aknoul", "أكنول", 34, 39, 3, 53, 1350),
            c(92, "Tizi Ouasli", "تيزي وسلي", 34, 46, 3, 48, 1450),
            c(93, "Boured", "بورد", 34, 44, 4, 6, 900),
            c(94, "Tahla", "تاهلة", 34, 3, 4, 26, 520),
            c(95, "Tissa", "تيسة", 34, 18, 4, 41, 310),
            c(96, "Karia Ba Mohamed", "قرية با محمد", 34, 22, 5, 13, 250),
            c(97, "Ketama", "كتامة", 34, 53, 4, 38, 1750),
            c(98, "Oued Amlil", "واد أمليل", 34, 11, 4, 17, 400),
            c(99, "Meknes", "مكناس", 33, 54, 5, 35, 600),
            c(100, "Ifrane", "يفرن", 33, 32, 5, 7, 1500),
            c(101, "El Hajeb", "الحاجب", 33, 41, 5, 23, 1160),
            c(102, "Moulay Driss Zerhoun", "زرهون", 34, 3, 5, 32, 860),
            c(103, "Azrou", "آزرو", 33, 26, 5, 14, 1430),
            c(104, "Marrakech", "مراكش", 31, 38, 8, 2, 600),
            c(105, "Kelaat Sraghna", "قلعة السراغنة", 32, 3, 7, 25, 550),
            c(106, "Essaouira", "الصويرة", 31, 31, 9, 47, 120),
            c(107, "Chichaoua", "شيشاوة", 31, 33, 8, 46, 500),
            c(108, "Benguerir", "بنجرير", 32, 14, 7, 58, 550),
            c(109, "Rehamna", "الرحامنة", 32, 29, 7, 55, 750),
            c(110, "Tamanar", "تمنار", 31, 0, 9, 41, 450),
            c(111, "Safi", "آسفي", 32, 18, 9, 15, 150),
            c(112, "Oualidia", "الوليدية", 32, 43, 9, 2, 100),
            c(113, "Youssoufia", "اليوسفية", 32, 15, 8, 32, 460),
            c(114, "Tassoultante", "تسلطانت", 31, 33, 7, 57, 600),
            c(115, "Tameslouht", "تامصلوحت", 31, 30, 8, 6, 600),
            c(116, "Ghattara", "قطارة", 31, 52, 8, 10, 600),
            c(117, "Agadir", "أكادير", 30, 23, 9, 34, 300),
            c(118, "Taroudant", "تارودانت", 30, 29, 8, 48, 300),
            c(119, "Tiznit", "تزنيت", 29, 42, 9, 44, 300),
            c(120, "Ighrem", "إغرم", 30, 5, 8, 28, 2000),
            c(121, "Taliouine", "تالوين", 30, 32, 7, 56, 1450),
            c(122, "Tafraout", "تافراوت", 29, 43, 8, 59, 1550),
            c(123, "Tata", "طاطا", 29, 45, 7, 59, 720),
            c(124, "Akka", "أقا", 29, 24, 8, 15, 1500),
            c(125, "Foum El Hassan", "فم لحصن", 29, 2, 8, 54, 1040),
            c(126, "Biougra", "بويكرة", 30, 13, 9, 22, 150),
            c(127, "Oulad Teima", "أولاد تايمة", 30, 24, 9, 13, 300),
            c(128, "Errachidia", "الرشيدية", 31, 56, 4, 27, 1000),
            c(129, "Rissani", "الريصاني", 31, 16, 4, 16, 1000),
            c(130, "Erfoud", "أرفود", 31, 25, 4, 14, 1000),
            c(131, "Tendit", "تنديت", 33, 40, 3, 38, 750),
            c(132, "Goulmima", "كلميمة", 31, 42, 4, 57, 1000),
            c(133, "Imilchil", "إملشيل", 32, 9, 5, 37, 2200),
            c(134, "Tinejdad", "تنجداد", 31, 30, 5, 2, 1000),
            c(135, "Rich", "الريش", 32, 16, 4, 28, 1350),
            c(136, "Midelt", "ميدلت", 32, 41, 4, 45, 1610),
            c(137, "Zagora", "زاكورة", 30, 19, 5, 51, 800),
            c(138, "Ouarzazate", "ورزازات", 30, 55, 6, 56, 1200),
            c(139, "Tinghir", "تنغير", 31, 30, 5, 32, 1500),
            c(140, "Skoura", "هسكورة", 31, 4, 6, 33, 1250),
            c(141, "Kelaat M'Gouna", "قلعة مكونة", 31, 14, 6, 9, 1500),
            c(142, "Agdz", "أكدز", 30, 42, 6, 27, 1550),
            c(143, "Boumalne Dades", "بومالن دادس", 31, 22, 6, 0, 1600),
            c(144, "Alnif", "النيف", 31, 7, 5, 11, 880),
            c(145, "Assoul", "أسول", 31, 56, 5, 11, 2800),
            c(146, "M'Semrir", "أمسمرير", 31, 42, 5, 49, 2100),
            c(147, "Tazzarine", "تازارين", 30, 46, 5, 34, 500),
            c(148, "Sidi Ifni", "سيدي إفني", 29, 23, 10, 11, 350),
            c(149, "Guelmim", "كلميم", 28, 59, 10, 4, 650),
            c(150, "Assa", "أسا", 28, 34, 9, 27, 300),
            c(151, "Zag", "الزاك", 28, 1, 9, 18, 400),
            c(152, "Tan-Tan", "طانطان", 28, 26, 11, 7, 300),
            c(153, "Bouizakarne", "بويزكارن", 29, 11, 9, 44, 580),
            c(154, "Al Mahbass", "المحبس", 27, 24, 9, 3, 450),
            c(155, "Lemseid", "لمسيد", 28, 1, 10, 48, 500),
            c(156, "Laayoune", "العيون", 27, 9, 13, 14, 100),
            c(157, "Smara", "السمارة", 26, 46, 11, 41, 300),
            c(158, "Boujdour", "بوجدور", 26, 8, 14, 32, 100),
            c(159, "Tarfaya", "طرفاية", 27, 56, 12, 56, 100),
            c(160, "Tifariti", "تفاريتي", 26, 10, 10, 34, 1000),
            c(161, "Boukraa", "بوكراع", 26, 22, 12, 50, 300),
            c(162, "Guelta Zemmur", "كلتة زمور", 25, 8, 12, 22, 300),
            c(163, "Amgala", "أمكالة", 26, 10, 11, 24, 300),
            c(164, "Akhfennir", "أخفنير", 28, 3, 12, 3, 300),
            c(165, "Dakhla", "الداخلة", 23, 42, 15, 59, 150),
            c(166, "Lagouira", "الكويرة", 20, 50, 17, 6, 100),
            c(167, "Aousserd", "أوسرد", 22, 33, 14, 18, 300),
            c(168, "Bir Gandouz", "بئر كندوز", 21, 37, 16, 28, 300),
            c(169, "Bir Anzarane", "بئر أنزاران", 23, 54, 14, 32, 400),
            c(301, "Sidi Abdeljalil", "خميس سيدي عبد الجليل", 34, 6, 4, 35, 590),
            c(302, "Oulad Ayad", "أولاد عياد", 34, 5, 4, 36, 300),
            c(304, "Matmata", "مطماطة", 34, 6, 4, 33, 150),
            c(305, "Imintanout", "إيمنتانوت", 31, 11, 8, 51, 900),
            c(306, "Sidi Ghanem", "سيدي غانم", 31, 18, 9, 27, 1000),
            c(307, "Tifentane", "تفنتان", 31, 21, 7, 31, 400),
            c(308, "Ait El Gak", "آيت القاق", 31, 14, 7, 47, 2600),
            c(309, "Agdal Imilchil", "أكدال أملشيل", 32, 1, 5, 29, 2200),
            c(310, "Agoudal", "اكودال املشيل ميدلت", 32, 1, 5, 29, 1200),
            c(311, "Akayouar", "أكايوار", 31, 16, 7, 49, 1200),
            c(312, "Ain El Aouda", "عين العودة", 33, 48, 6, 47, 200),
            c(313, "Askin", "أسكين", 31, 20, 7, 46, 1100),
            c(314, "Ait Ourir", "آيت ورير", 31, 34, 7, 39, 700),
            c(315, "Moulay Brahim", "زاوية مولاي ابراهيم", 31, 17, 7, 58, 1200),
            c(316, "Toulkoult", "تولكولت", 31, 14, 9, 4, 1200),
            c(317, "Ikes", "إيكس", 30, 57, 7, 51, 2500),
            c(318, "Guers", "كرس", 31, 32, 7, 38, 2000),
            c(319, "Tissint", "تيسنت", 29, 53, 7, 18, 1400),
            c(320, "Foum Zguid", "فم زكيد", 30, 5, 6, 52, 1500),
            c(321, "Ksar Ich", "قصر إيش", 32, 31, 1, 1, 1250),
            c(322, "Imin Tlat", "إيمين ثلاث", 31, 38, 6, 32, 1010),    };

    private Cities() {}

    /** The city with this ministry code, or Rabat for an unknown one. */
    public static City byCode(int code) {
        for (City city : ALL) {
            if (city.code == code) return city;
        }
        return ALL[0];
    }

    /** All cities in alphabetical order for the language shown. */
    public static List<City> sorted(boolean arabic) {
        Collator collator = Collator.getInstance(arabic ? new Locale("ar") : Locale.FRENCH);
        List<City> list = new ArrayList<>(Arrays.asList(ALL));
        Collections.sort(list, (a, b) -> collator.compare(a.name(arabic), b.name(arabic)));
        return list;
    }
}

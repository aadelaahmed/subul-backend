-- The first ten abwab from the content sheet. Unpublished until reviewed with a student of knowledge;
-- publish each one through PUT /api/v1/admin/babs/{id} once it has clips.
INSERT INTO babs (slug, name, description, sort_order, is_published) VALUES
    ('tawba',          'التوبة',                          'للي وقع في ذنب وعايز يرجع لربنا',            1,  false),
    ('sabr',           'الصبر',                           'للي عنده ابتلاء أو ضغط ومش قادر يستحمل',     2,  false),
    ('tawakkul',       'التوكل واليقين',                  'للي قلقان على رزقه أو مستقبله',              3,  false),
    ('rajaa',          'الرجاء وحسن الظن بالله',          'للي يائس أو حاسس إن ربنا مش هيسامحه',        4,  false),
    ('ikhlas',         'الإخلاص والنية',                  'للي بيعمل الخير وخايف من الرياء',            5,  false),
    ('istiqama',       'الاستقامة والثبات',               'للي بيبدأ كويس وبعدين بيفتر',                6,  false),
    ('khushu',         'الخشوع في الصلاة',                'للي بيصلي ومش حاسس بصلاته',                  7,  false),
    ('birr',           'بر الوالدين',                     'للي عنده مشاكل مع أهله',                     8,  false),
    ('amr-bil-maruf',  'الأمر بالمعروف والنهي عن المنكر', 'إزاي تنصح غيرك بحكمة ومن غير ما تنفّره',     9,  false),
    ('ghadd-al-basar', 'غض البصر وحفظ النفس',             'للي بيجاهد نفسه وشهوته',                     10, false);

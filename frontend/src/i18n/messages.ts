/**
 * Bảng dịch giao diện: câu tiếng Việt trong code → [tiếng Anh, tiếng Nhật].
 * `{n}` là giá trị chèn vào; `{n|document|documents}` là chữ theo số ít, số nhiều.
 */
export const MESSAGES = {
  // Khung trang, dùng chung
  Dashboard: ['Dashboard', 'ダッシュボード'],
  'Tài liệu của tôi': ['My documents', 'マイドキュメント'],
  'AI Chat': ['AI Chat', 'AIチャット'],
  Wiki: ['Wiki', 'Wiki'],
  'Danh mục': ['Categories', 'カテゴリ'],
  'Cài đặt': ['Settings', '設定'],
  'Mini MyDocs – trang chủ': ['Mini MyDocs – home', 'Mini MyDocs – ホーム'],
  'Dung lượng và lượt AI': ['Storage and AI usage', '容量とAI利用回数'],
  'Menu chính': ['Main menu', 'メインメニュー'],
  'Đăng xuất': ['Log out', 'ログアウト'],
  'Đóng menu': ['Close menu', 'メニューを閉じる'],
  'Mở menu': ['Open menu', 'メニューを開く'],
  'Chưa đăng xuất được, vui lòng kiểm tra kết nối rồi thử lại.': [
    'Could not log out. Check your connection and try again.',
    'ログアウトできませんでした。接続を確認して、もう一度お試しください。',
  ],
  'Đang tải…': ['Loading…', '読み込み中…'],
  'Thử lại': ['Try again', '再試行'],
  Hủy: ['Cancel', 'キャンセル'],
  Lưu: ['Save', '保存'],
  Xóa: ['Delete', '削除'],
  Sửa: ['Edit', '編集'],
  Đóng: ['Close', '閉じる'],
  'Ẩn ký tự': ['Hide characters', '文字を隠す'],
  'Hiện ký tự': ['Show characters', '文字を表示'],
  'Ảnh đại diện': ['Profile picture', 'プロフィール画像'],
  'Màn hình này đang được xây dựng.': ['This page is under construction.', 'このページは準備中です。'],
  'Ngôn ngữ': ['Language', '言語'],
  'Giao diện': ['Theme', 'テーマ'],
  'Theo máy': ['System', 'システムに合わせる'],
  Sáng: ['Light', 'ライト'],
  Tối: ['Dark', 'ダーク'],
  'Không kết nối được máy chủ, vui lòng thử lại.': [
    'Could not reach the server. Please try again.',
    'サーバーに接続できません。もう一度お試しください。',
  ],

  // Tài khoản
  'Tài khoản': ['Account', 'アカウント'],
  'Đăng nhập': ['Log in', 'ログイン'],
  'Đăng ký': ['Sign up', '新規登録'],
  Email: ['Email', 'メールアドレス'],
  'Mật khẩu': ['Password', 'パスワード'],
  'Họ tên': ['Full name', '氏名'],
  'Nhập thông tin tài khoản để truy cập kho tài liệu của bạn.': [
    'Enter your account details to open your library.',
    'アカウント情報を入力して、ライブラリを開きます。',
  ],
  'Tạo tài khoản để bắt đầu quản lý kho tài liệu của bạn.': [
    'Create an account to start managing your documents.',
    'アカウントを作成して、ドキュメントの管理を始めましょう。',
  ],
  'Vui lòng nhập email và mật khẩu.': [
    'Enter your email and password.',
    'メールアドレスとパスワードを入力してください。',
  ],
  'Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.': [
    'Your session has expired. Please log in again.',
    'セッションの有効期限が切れました。もう一度ログインしてください。',
  ],
  'Đăng ký thành công, mời bạn đăng nhập.': [
    'Your account is ready. Please log in.',
    '登録が完了しました。ログインしてください。',
  ],
  'Tài khoản tạm khóa đăng nhập 15 phút sau 5 lần sai': [
    'Login is locked for 15 minutes after 5 failed attempts',
    '5回失敗すると、ログインが15分間ロックされます',
  ],
  'Chưa có tài khoản?': ['No account yet?', 'アカウントをお持ちでない方は'],
  'Đã có tài khoản?': ['Already have an account?', 'アカウントをお持ちの方は'],
  'Vui lòng nhập họ tên': ['Enter your full name', '氏名を入力してください'],
  'Email không hợp lệ': ['Invalid email address', 'メールアドレスが正しくありません'],
  'Tối thiểu 8 ký tự, có cả chữ và số': [
    'At least 8 characters, with both letters and numbers',
    '8文字以上で、文字と数字の両方を含めてください',
  ],
  'Mật khẩu yếu: cần tối thiểu 8 ký tự, có cả chữ và số': [
    'Weak password: use at least 8 characters with both letters and numbers',
    'パスワードが弱すぎます。8文字以上で、文字と数字の両方を含めてください',
  ],
  'Tóm tắt có cấu trúc': ['Structured summaries', '構造化された要約'],
  'Nắm nhanh nội dung chính của tài liệu dài.': [
    'Get the main points of a long document quickly.',
    '長いドキュメントの要点をすばやく把握できます。',
  ],
  'Hỏi đáp có nguồn và số trang': ['Answers with sources and page numbers', '出典とページ番号付きの回答'],
  'Câu trả lời đi kèm trích dẫn tới đúng trang.': [
    'Every answer cites the exact page.',
    '回答には該当ページへの引用が付きます。',
  ],
  'Tài liệu riêng tư': ['Private documents', 'ドキュメントは非公開'],
  'Chỉ bạn xem và quản lý được tài liệu của mình.': [
    'Only you can see and manage your documents.',
    '自分のドキュメントを閲覧・管理できるのは自分だけです。',
  ],
  'Tải PDF hoặc Word lên, AI tóm tắt và trả lời kèm trích dẫn trang': [
    'Upload a PDF or Word file; AI summarises it and answers with page citations',
    'PDFやWordをアップロードすると、AIが要約し、ページの引用付きで回答します',
  ],

  // Trang giới thiệu
  'Hỏi đáp với tài liệu của bạn': ['Ask your documents', 'ドキュメントに質問する'],
  'Hỏi tài liệu của bạn.': ['Ask your documents.', 'ドキュメントに質問する。'],
  'Biết câu trả lời nằm ở trang nào.': ['Know which page the answer is on.', '答えが何ページにあるか分かる。'],
  'Tải PDF hoặc Word lên. Mini MyDocs đọc từng trang, tóm tắt và trả lời câu hỏi kèm nguồn để bạn tự kiểm tra.': [
    'Upload a PDF or Word file. Mini MyDocs reads every page, summarises it and answers questions with sources you can check yourself.',
    'PDFやWordをアップロードすると、Mini MyDocsが全ページを読み、要約し、質問に出典付きで答えます。出典は自分で確かめられます。',
  ],
  'Dùng thử': ['Try it', '試してみる'],
  'Xem mã nguồn': ['View source code', 'ソースコードを見る'],
  'Mã nguồn trên GitHub': ['Source code on GitHub', 'GitHubのソースコード'],
  'Mỗi câu trả lời đều chỉ về trang gốc': [
    'Every answer points back to its page',
    'すべての回答が元のページにつながる',
  ],
  'Ví dụ với bản hợp đồng thuê nhà mẫu ở trên.': [
    'An example using the sample lease above.',
    '上のサンプル賃貸契約書を使った例です。',
  ],
  'Muốn chấm dứt hợp đồng trước hạn thì phải làm gì?': [
    'What do I have to do to end the lease early?',
    '契約を途中で解約するにはどうすればいいですか？',
  ],
  'Bạn phải báo bằng văn bản ít nhất 30 ngày. Nếu bên thuê báo không đủ thời gian thì mất tiền cọc. [1]': [
    'You must give at least 30 days’ written notice. A tenant who gives less notice loses the deposit. [1]',
    '30日以上前に書面で通知する必要があります。借主の通知が期限に足りない場合、敷金は返還されません。[1]',
  ],
  '[1] Hợp đồng thuê nhà, trang 2': ['[1] House lease, page 2', '[1] 賃貸契約書、2ページ'],
  'Đoạn gốc ở trang 2 được tô sáng': [
    'The original passage on page 2, highlighted',
    '2ページの元の文章がハイライトされます',
  ],
  'Đọc ít hơn, tìm lại nhanh hơn': ['Read less, find it again faster', '読む量は少なく、探すのは速く'],
  'Rút ý chính của cả tài liệu hoặc một khoảng trang, kèm số trang để mở lại đúng chỗ.': [
    'Pull out the key points of a whole document or a page range, with page numbers to go back to.',
    'ドキュメント全体または指定したページ範囲の要点を、元の場所に戻れるページ番号付きで抜き出します。',
  ],
  'Hỏi đáp có nguồn': ['Answers with sources', '出典付きの回答'],
  'Hỏi một tài liệu, một danh mục hoặc cả thư viện. Bấm vào nguồn để mở đúng trang.': [
    'Ask one document, a category or your whole library. Click a source to open the exact page.',
    '1つのドキュメント、カテゴリ、またはライブラリ全体に質問できます。出典をクリックすると該当ページが開きます。',
  ],
  'Tìm theo ý nghĩa': ['Search by meaning', '意味で検索'],
  'Gõ điều bạn nhớ mang máng, không cần đúng từng chữ trong tài liệu.': [
    'Type what you vaguely remember; it doesn’t have to match the document word for word.',
    'うろ覚えの内容を入力するだけ。ドキュメントの文言と一致している必要はありません。',
  ],
  'Mỗi tài liệu thành một trang ghi chú, có mục lục chung, tải về được dưới dạng Markdown.': [
    'Each document becomes a page of notes with a shared index, ready to download as Markdown.',
    '各ドキュメントが1ページのノートになり、共通の目次が付きます。Markdownでダウンロードできます。',
  ],
  'Nhận PDF, .docx và .doc, mỗi tệp tối đa 20 MB và 300 trang. PDF scan được nhận dạng chữ, tối đa 50 trang.': [
    'Accepts PDF, .docx and .doc, up to 20 MB and 300 pages per file. Text in scanned PDFs is recognised, up to 50 pages.',
    'PDF、.docx、.docに対応（1ファイル20 MB、300ページまで）。スキャンPDFは50ページまで文字認識します。',
  ],
  'Chữ trong tài liệu được gửi tới Google Gemini ngay khi tài liệu được xử lý, và khi bạn tóm tắt, hỏi đáp, tìm kiếm, tạo wiki hoặc tạo thẻ ôn tập (kèm câu hỏi của các thẻ đã có). Tệp gốc thì không.':
    [
      'Text from your documents is sent to Google Gemini as soon as a document is processed, and when you summarise, ask, search, build the wiki or create study cards (along with the questions on your existing cards). The original files are not.',
      'ドキュメントのテキストは、処理された時点、および要約・質問・検索・Wiki作成・復習カード作成（既存カードの質問文を含む）の際にGoogle Geminiへ送信されます。元のファイルは送信されません。',
    ],
  'Hình minh họa: trang PDF và Word đi qua một vạch quét, chữ trên trang được đọc ra kèm số trang.': [
    'Illustration: PDF and Word pages pass a scan line and their text is read out with page numbers.',
    'イメージ図：PDFとWordのページがスキャンラインを通過し、テキストがページ番号付きで読み取られます。',
  ],
  'Chạy tiếp': ['Resume', '再開'],
  'Tạm dừng': ['Pause', '一時停止'],
  'Hợp đồng thuê nhà.docx': ['House lease.docx', '賃貸契約書.docx'],
  'Nhập môn cơ sở dữ liệu.pdf': ['Introduction to databases.pdf', 'データベース入門.pdf'],
  'HỢP ĐỒNG THUÊ NHÀ': ['HOUSE LEASE', '賃貸契約書'],
  'Điều 2. Thời hạn': ['Article 2. Term', '第2条　契約期間'],
  'Thời hạn thuê là 12 tháng, tính từ ngày 01/03/2027.': [
    'The lease runs for 12 months from 1 March 2027.',
    '契約期間は2027年3月1日から12か月とする。',
  ],
  'Điều 3. Tiền thuê và đặt cọc': ['Article 3. Rent and deposit', '第3条　賃料および敷金'],
  'Tiền thuê là 9.500.000 đồng mỗi tháng, trả trước ngày 05 hằng tháng bằng chuyển khoản. Bên B đặt cọc hai tháng tiền thuê, tức 19.000.000 đồng.':
    [
      'Rent is 9,500,000 dong a month, paid by bank transfer before the 5th of each month. Party B pays a deposit of two months’ rent, or 19,000,000 dong.',
      '賃料は月額9,500,000ドンとし、毎月5日までに銀行振込で支払う。乙は敷金として賃料2か月分、19,000,000ドンを預ける。',
    ],
  'Điều 4. Chi phí khác': ['Article 4. Other costs', '第4条　その他の費用'],
  'Bên B tự trả tiền điện theo giá nhà nước, tiền nước 25.000 đồng mỗi mét khối, phí quản lý 450.000 đồng mỗi tháng.': [
    'Party B pays for electricity at the state rate, water at 25,000 dong per cubic metre and a management fee of 450,000 dong a month.',
    '乙は、電気代を公定料金で、水道代を1立方メートルあたり25,000ドンで、管理費を月額450,000ドンで負担する。',
  ],
  'Điều 5. Sửa chữa': ['Article 5. Repairs', '第5条　修繕'],
  'Bên A sửa các hư hỏng về kết cấu, đường ống và thiết bị do hao mòn tự nhiên trong vòng 7 ngày kể từ khi được báo.': [
    'Party A repairs damage to the structure, pipes and equipment caused by normal wear within 7 days of being told.',
    '甲は、通常の損耗による構造、配管、設備の損傷を、通知を受けてから7日以内に修繕する。',
  ],
  'Điều 6. Chấm dứt hợp đồng': ['Article 6. Termination', '第6条　解約'],
  'Bên nào muốn chấm dứt trước hạn phải báo bằng văn bản ít nhất 30 ngày. Bên B báo không đủ thời gian thì mất tiền cọc.':
    [
      'A party wishing to end the lease early must give at least 30 days’ written notice. If Party B gives less notice, it loses the deposit.',
      '期間満了前に解約を希望する当事者は、30日以上前に書面で通知しなければならない。乙の通知が期限に足りない場合、敷金は返還されない。',
    ],
  'Bên A báo không đủ thời gian thì trả lại tiền cọc và bồi thường thêm một tháng tiền thuê.': [
    'If Party A gives less notice, it returns the deposit and pays one more month’s rent as compensation.',
    '甲の通知が期限に足りない場合、甲は敷金を返還し、さらに賃料1か月分を賠償する。',
  ],
  'Nhập môn cơ sở dữ liệu quan hệ': ['Introduction to relational databases', 'リレーショナルデータベース入門'],
  '1. Bảng, dòng và khóa': ['1. Tables, rows and keys', '1. 表、行、キー'],
  'Cơ sở dữ liệu quan hệ lưu dữ liệu trong các bảng. Mỗi dòng là một bản ghi, mỗi cột là một thuộc tính.': [
    'A relational database stores data in tables. Each row is a record and each column is an attribute.',
    'リレーショナルデータベースはデータを表に保存する。各行はレコード、各列は属性である。',
  ],
  '2. Chuẩn hóa': ['2. Normalisation', '2. 正規化'],
  'Dạng chuẩn 1 yêu cầu mỗi ô chỉ chứa một giá trị. Dạng chuẩn 2 yêu cầu mọi cột không khóa phụ thuộc vào toàn bộ khóa chính.':
    [
      'First normal form requires each cell to hold a single value. Second normal form requires every non-key column to depend on the whole primary key.',
      '第1正規形では、各セルに値を1つだけ入れる。第2正規形では、キー以外のすべての列が主キー全体に従属する必要がある。',
    ],
  '3. Chỉ mục': ['3. Indexes', '3. インデックス'],
  'Chỉ mục B-tree giúp tìm một dòng mà không phải đọc cả bảng. Đổi lại, mỗi lần thêm, sửa, xóa phải cập nhật thêm chỉ mục nên ghi chậm hơn và tốn dung lượng. Với chỉ mục nhiều cột, thứ tự cột quan trọng: truy vấn phải dùng cột đứng đầu thì mới tận dụng được.':
    [
      'A B-tree index finds a row without reading the whole table. In return, every insert, update and delete must also update the index, so writes are slower and take more space. In a multi-column index the column order matters: a query must use the leading column to benefit.',
      'B-treeインデックスを使うと、表全体を読まずに行を見つけられる。その代わり、追加・更新・削除のたびにインデックスも更新するため、書き込みは遅くなり、容量も増える。複合インデックスでは列の順序が重要で、先頭の列を使うクエリでなければ効果がない。',
    ],
  '4. Giao dịch': ['4. Transactions', '4. トランザクション'],
  'Giao dịch gom nhiều câu lệnh thành một đơn vị, có bốn tính chất ACID: nguyên tử, nhất quán, cô lập và bền vững. Mức cô lập mặc định của InnoDB trong MySQL là REPEATABLE READ. Deadlock xảy ra khi hai giao dịch chờ khóa của nhau.':
    [
      'A transaction groups several statements into one unit with the four ACID properties: atomicity, consistency, isolation and durability. The default isolation level of InnoDB in MySQL is REPEATABLE READ. A deadlock happens when two transactions wait for each other’s locks.',
      'トランザクションは複数の文を1つの単位にまとめ、原子性・一貫性・独立性・永続性という4つのACID特性を持つ。MySQLのInnoDBの既定の分離レベルはREPEATABLE READである。デッドロックは、2つのトランザクションが互いのロックを待つときに起こる。',
    ],

  // Dashboard và số liệu sử dụng AI
  'Tải lên tài liệu': ['Upload documents', 'ドキュメントをアップロード'],
  'Bạn chưa có tài liệu nào.': ['You have no documents yet.', 'ドキュメントはまだありません。'],
  'Tải lên tài liệu đầu tiên': ['Upload your first document', '最初のドキュメントをアップロード'],
  'Tổng số tài liệu': ['Total documents', 'ドキュメント総数'],
  'Bản tóm tắt (30 ngày)': ['Summaries (30 days)', '要約（30日間）'],
  'Câu hỏi AI (30 ngày)': ['AI questions (30 days)', 'AIへの質問（30日間）'],
  'Tài liệu theo danh mục': ['Documents by category', 'カテゴリ別ドキュメント'],
  'Tải lên gần đây': ['Recent uploads', '最近のアップロード'],
  'Xem tất cả': ['View all', 'すべて表示'],
  'Sử dụng AI': ['AI usage', 'AIの利用状況'],
  'Sử dụng AI (30 ngày)': ['AI usage (30 days)', 'AIの利用状況（30日間）'],
  'Chưa dùng AI trong 30 ngày qua.': ['No AI usage in the last 30 days.', '過去30日間にAIの利用はありません。'],
  'Lượt dùng AI': ['AI requests', 'AIの利用回数'],
  'Token ước tính': ['Estimated tokens', '推定トークン数'],
  '{n} token': ['{n} tokens', '{n}トークン'],
  '{chat} câu hỏi, {summary} tóm tắt, {wiki} trang wiki': [
    '{chat} {chat|question|questions}, {summary} {summary|summary|summaries}, {wiki} {wiki|wiki page|wiki pages}',
    '質問{chat}件、要約{summary}件、Wiki {wiki}ページ',
  ],
  'Số lượt chỉ được đếm từ khi ứng dụng có hạn mức AI theo ngày, nên ngày cũ hơn chỉ có token.': [
    'Requests are only counted since daily AI limits were introduced, so older days show tokens only.',
    '利用回数は1日の上限が導入されてから記録しているため、それより前の日はトークン数のみです。',
  ],
  'Xem bảng số liệu': ['View data table', 'データを表で見る'],
  Ngày: ['Date', '日付'],
  Token: ['Tokens', 'トークン'],
  'tổng {total}, cao nhất {peak} vào {date}': [
    'total {total}, peak {peak} on {date}',
    '合計{total}、最大{peak}（{date}）',
  ],
  'chưa có số liệu': ['no data yet', 'データなし'],
  tổng: ['total', '合計'],
  '{title} 30 ngày: {summary}': ['{title} over 30 days: {summary}', '{title}（30日間）：{summary}'],
  'Chú giải': ['Legend', '凡例'],
  'Trang wiki': ['Wiki pages', 'Wikiページ'],
  'Đã dùng {used} / {limit}, còn {left}': [
    '{used} of {limit} used, {left} left',
    '{used} / {limit} 使用済み、残り{left}',
  ],
  '{name} đã dùng': ['{name} used', '{name}の使用量'],
  'Lượt mới có từ 00:00 mỗi ngày (giờ Việt Nam).': [
    'Limits reset at 00:00 every day (Vietnam time).',
    '上限は毎日0:00（ベトナム時間）にリセットされます。',
  ],
  '30 ngày qua: {chat} câu hỏi, {summary} tóm tắt, {wiki} trang wiki, khoảng {tokens} token.': [
    'Last 30 days: {chat} {chat|question|questions}, {summary} {summary|summary|summaries}, {wiki} {wiki|wiki page|wiki pages}, about {tokens} tokens.',
    '過去30日間：質問{chat}件、要約{summary}件、Wiki {wiki}ページ、約{tokens}トークン。',
  ],

  // Danh sách tài liệu
  'Quản lý, phân loại và xử lý tài liệu PDF và Word của bạn.': [
    'Manage, sort and process your PDF and Word documents.',
    'PDFやWordのドキュメントを管理・分類・処理します。',
  ],
  'Tìm theo tiêu đề': ['Search by title', 'タイトルで検索'],
  'Tìm theo tiêu đề…': ['Search by title…', 'タイトルで検索…'],
  'Mọi danh mục': ['All categories', 'すべてのカテゴリ'],
  'Chưa phân loại': ['Uncategorised', '未分類'],
  'Trạng thái': ['Status', 'ステータス'],
  'Mọi trạng thái': ['All statuses', 'すべてのステータス'],
  Tag: ['Tags', 'タグ'],
  'Mọi tag': ['All tags', 'すべてのタグ'],
  'Tag đang lọc': ['Current tag', '絞り込み中のタグ'],
  'Yêu thích': ['Favourites', 'お気に入り'],
  'Sắp xếp': ['Sort', '並べ替え'],
  'Mới nhất': ['Newest', '新しい順'],
  'Cũ nhất': ['Oldest', '古い順'],
  'Tên A → Z': ['Name A → Z', '名前 A → Z'],
  'Tên Z → A': ['Name Z → A', '名前 Z → A'],
  'Dung lượng lớn nhất': ['Largest', 'サイズの大きい順'],
  'Không có tài liệu khớp bộ lọc.': ['No documents match the filters.', '条件に合うドキュメントがありません。'],
  'Xóa bộ lọc': ['Clear filters', '絞り込みを解除'],
  'Tiêu đề': ['Title', 'タイトル'],
  'Số trang': ['Pages', 'ページ数'],
  'Dung lượng': ['Size', 'サイズ'],
  'Ngày tải': ['Uploaded', 'アップロード日'],
  'Thao tác': ['Actions', '操作'],
  'Lọc theo tag {name}': ['Filter by tag {name}', 'タグ「{name}」で絞り込む'],
  '{n} trang': ['{n} {n|page|pages}', '{n}ページ'],
  '{n} tài liệu': ['{n} {n|document|documents}', '{n}件のドキュメント'],
  'Đổi tên': ['Rename', '名前を変更'],
  'Đổi danh mục': ['Change category', 'カテゴリを変更'],
  'Gắn tag': ['Edit tags', 'タグを編集'],
  'Xử lý lại': ['Process again', '再処理'],
  'Hiển thị {from}–{to} trên {total} tài liệu': [
    'Showing {from}–{to} of {total} {total|document|documents}',
    '{total}件中 {from}–{to}件を表示',
  ],
  'Trang trước': ['Previous page', '前のページ'],
  'Trang sau': ['Next page', '次のページ'],
  'Đang xử lý lại tài liệu.': ['Processing the document again.', 'ドキュメントを再処理しています。'],
  'Đã bỏ khỏi yêu thích.': ['Removed from favourites.', 'お気に入りから削除しました。'],
  'Đã thêm vào yêu thích.': ['Added to favourites.', 'お気に入りに追加しました。'],
  'Bỏ yêu thích': ['Remove from favourites', 'お気に入りから削除'],
  'Đánh dấu yêu thích': ['Add to favourites', 'お気に入りに追加'],
  'Xóa tài liệu?': ['Delete document?', 'ドキュメントを削除しますか？'],
  'Xóa tài liệu': ['Delete document', 'ドキュメントを削除'],
  'Đã xóa tài liệu.': ['Document deleted.', 'ドキュメントを削除しました。'],
  '“{title}” cùng bản tóm tắt và lịch sử hỏi đáp sẽ bị xóa vĩnh viễn, không khôi phục được.': [
    '“{title}”, its summaries and its chat history will be permanently deleted. This can’t be undone.',
    '「{title}」とその要約、質問の履歴が完全に削除されます。元に戻すことはできません。',
  ],
  'Đổi tên tài liệu': ['Rename document', 'ドキュメント名を変更'],
  'Tiêu đề không được để trống': ['The title can’t be empty', 'タイトルを入力してください'],
  'Đã đổi tên tài liệu.': ['Document renamed.', 'ドキュメント名を変更しました。'],
  'Đã đổi danh mục.': ['Category changed.', 'カテゴリを変更しました。'],
  'Danh mục mới': ['New category', '新しいカテゴリ'],
  'Mỗi tài liệu có tối đa {n} tag.': [
    'A document can have at most {n} tags.',
    'タグは1つのドキュメントにつき{n}個までです。',
  ],
  'Mỗi tag dài tối đa {n} ký tự.': ['A tag can have at most {n} characters.', 'タグは{n}文字までです。'],
  'Đã cập nhật tag.': ['Tags updated.', 'タグを更新しました。'],
  'Cách nhau bằng dấu phẩy, ví dụ: Java, thi cuối kỳ. Để trống là bỏ hết tag.': [
    'Separate with commas, for example: Java, final exam. Leave empty to remove all tags.',
    'カンマ区切りで入力します（例：Java, 期末試験）。空欄にするとすべてのタグが外れます。',
  ],
  'Thêm tag {name}': ['Add tag {name}', 'タグ「{name}」を追加'],
  'Đã tải lên': ['Uploaded', 'アップロード済み'],
  'Đang xử lý': ['Processing', '処理中'],
  'Sẵn sàng': ['Ready', '準備完了'],
  Lỗi: ['Failed', 'エラー'],

  // Tải lên
  'Tải lên': ['Upload', 'アップロード'],
  'Kéo thả PDF hoặc Word vào đây, tối đa {n} file, mỗi file ≤ 20 MB': [
    'Drop PDF or Word files here, up to {n} files, 20 MB each',
    'PDFまたはWordをここにドロップ（最大{n}ファイル、各20 MBまで）',
  ],
  'Mỗi lần chỉ tải tối đa {n} file.': [
    'You can upload at most {n} files at a time.',
    '一度にアップロードできるのは{n}ファイルまでです。',
  ],
  'Danh mục cho file tải lên': ['Category for uploaded files', 'アップロードするファイルのカテゴリ'],
  'Chọn file': ['Choose files', 'ファイルを選択'],
  'Chọn file PDF hoặc Word': ['Choose PDF or Word files', 'PDFまたはWordファイルを選択'],
  'Đang chờ tải': ['Waiting to upload', 'アップロード待ち'],
  'Tiến trình {name}': ['Upload progress of {name}', '{name}の進行状況'],
  'Vẫn tải lên': ['Upload anyway', 'それでもアップロード'],
  Bỏ: ['Dismiss', '閉じる'],
  'Chỉ hỗ trợ file PDF hoặc Word': ['Only PDF and Word files are supported', 'PDFとWordファイルのみ対応しています'],
  'Không đọc được file.': ['The file can’t be read.', 'ファイルを読み取れません。'],
  'File vượt quá 20 MB.': ['The file is larger than 20 MB.', 'ファイルが20 MBを超えています。'],
  'Tài liệu đã tồn tại: {title}': ['This document already exists: {title}', 'このドキュメントは既にあります：{title}'],

  // Trang tài liệu và trình xem PDF
  'Về Tài liệu của tôi': ['Back to My documents', 'マイドキュメントに戻る'],
  'Tài liệu': ['Documents', 'ドキュメント'],
  'Không tìm thấy tài liệu.': ['Document not found.', 'ドキュメントが見つかりません。'],
  'Đang chuyển file Word sang PDF để xem…': [
    'Converting the Word file to PDF for viewing…',
    '表示用にWordファイルをPDFに変換しています…',
  ],
  'Định dạng': ['Format', '形式'],
  'Tải về ({type})': ['Download ({type})', 'ダウンロード（{type}）'],
  'Tải bản PDF': ['Download as PDF', 'PDF版をダウンロード'],
  'Tóm tắt và hỏi đáp dùng được khi tài liệu ở trạng thái Sẵn sàng.': [
    'Summaries and Q&A are available once the document is Ready.',
    '要約と質問は、ドキュメントが「準備完了」になると利用できます。',
  ],
  'Đang tải file…': ['Loading file…', 'ファイルを読み込み中…'],
  'PDF này được đặt mật khẩu nên không xem được ở đây. Bạn có thể tải về.': [
    'This PDF is password-protected and can’t be shown here. You can download it instead.',
    'このPDFはパスワードで保護されているため、ここでは表示できません。ダウンロードはできます。',
  ],
  'Trang đang xem': ['Current page', '表示中のページ'],
  'Thu nhỏ': ['Zoom out', '縮小'],
  Vừa: ['Fit', '幅に合わせる'],
  'Phóng to': ['Zoom in', '拡大'],
  'Vừa chiều rộng': ['Fit width', '幅に合わせる'],
  'Không mở được file PDF này.': ['This PDF can’t be opened.', 'このPDFを開けません。'],

  // Tóm tắt
  'Tóm tắt': ['Summary', '要約'],
  'Hỏi đáp': ['Q&A', '質問'],
  'Ý chính': ['Key points', '要点'],
  Ngắn: ['Short', '短め'],
  'Chi tiết': ['Detailed', '詳細'],
  'Câu hỏi ôn tập': ['Review questions', '復習問題'],
  'Kiểu tóm tắt': ['Summary style', '要約のスタイル'],
  'Từ trang': ['From page', '開始ページ'],
  'Đến trang': ['To page', '終了ページ'],
  'Bản đã lưu': ['Saved versions', '保存済みの要約'],
  'Nhập cả hai ô bằng số nguyên, trang đầu không lớn hơn trang cuối (bỏ trống là cả tài liệu).': [
    'Fill in both boxes with whole numbers, the first page not after the last (leave empty for the whole document).',
    '両方の欄に整数を入力してください。開始ページは終了ページ以下にします（空欄ならドキュメント全体）。',
  ],
  'Đang tóm tắt, tài liệu dài có thể mất vài phút…': [
    'Summarising… a long document can take a few minutes.',
    '要約しています。長いドキュメントでは数分かかることがあります…',
  ],
  'Trang {page}': ['Page {page}', '{page}ページ'],
  'trang {pages}': ['p. {pages}', '{pages}ページ'],
  'Đáp án': ['Answer', '答え'],
  'Đáp án: {text}': ['Answer: {text}', '答え：{text}'],
  'Từ khóa': ['Keywords', 'キーワード'],
  'Từ khóa: {list}': ['Keywords: {list}', 'キーワード：{list}'],
  'Tải Markdown': ['Download Markdown', 'Markdownをダウンロード'],
  'Xuất PDF': ['Export PDF', 'PDFに書き出す'],
  'Tạo lúc {time}': ['Created {time}', '作成日時：{time}'],
  'tạo lúc {time}': ['created {time}', '作成日時：{time}'],
  'Chưa có bản tóm tắt cho tài liệu này.': [
    'This document has no summary yet.',
    'このドキュメントの要約はまだありません。',
  ],
  'Chưa có bản tóm tắt cho kiểu và khoảng trang đang chọn.': [
    'There is no summary for the selected style and pages yet.',
    '選択中のスタイルとページ範囲の要約はまだありません。',
  ],
  'Tạo lại': ['Create again', '作り直す'],
  'Tạo tóm tắt': ['Create summary', '要約を作成'],

  // Hỏi đáp
  'Cuộc trò chuyện mới': ['New conversation', '新しい会話'],
  'Chọn phạm vi tài liệu mà AI được dùng để trả lời.': [
    'Choose which documents the AI may use to answer.',
    'AIが回答に使うドキュメントの範囲を選びます。',
  ],
  'Phạm vi hỏi': ['Scope', '質問の範囲'],
  'Một tài liệu': ['One document', '1つのドキュメント'],
  'Nhiều tài liệu': ['Several documents', '複数のドキュメント'],
  'Toàn bộ thư viện': ['Whole library', 'ライブラリ全体'],
  'AI tìm câu trả lời trong mọi tài liệu sẵn sàng của bạn ({n} tài liệu), kể cả tài liệu tải lên sau khi tạo phiên. Mỗi nguồn ghi rõ tên tài liệu và trang.':
    [
      'AI looks for the answer in all your ready documents ({n} {n|document|documents}), including ones uploaded after the chat was created. Each source shows the document name and page.',
      'AIは準備完了のすべてのドキュメント（{n}件）から答えを探します。会話の作成後にアップロードしたものも含みます。各出典にはドキュメント名とページが表示されます。',
    ],
  'Chọn tài liệu để hỏi': ['Choose a document to ask', '質問するドキュメントを選択'],
  'Chọn tài liệu': ['Choose documents', 'ドキュメントを選択'],
  'Theo danh mục': ['By category', 'カテゴリ別'],
  'Chọn danh mục': ['Choose a category', 'カテゴリを選択'],
  'Bắt đầu hỏi': ['Start asking', '質問を始める'],
  'Chưa có tài liệu nào sẵn sàng để hỏi đáp.': [
    'No documents are ready for questions yet.',
    '質問できるドキュメントがまだありません。',
  ],
  'Danh sách phiên': ['Chat list', '会話一覧'],
  'Phiên chat': ['Chats', '会話'],
  'Phiên mới': ['New chat', '新しい会話'],
  'Chat mới': ['New chat', '新しい会話'],
  'Chưa có phiên nào.': ['No chats yet.', '会話はまだありません。'],
  'Hôm nay': ['Today', '今日'],
  'Trước đó': ['Earlier', 'それ以前'],
  'Đổi tên phiên': ['Rename chat', '会話名を変更'],
  'Tên phiên': ['Chat name', '会話名'],
  'Xóa phiên': ['Delete chat', '会話を削除'],
  'Xóa phiên chat?': ['Delete chat?', '会話を削除しますか？'],
  'Câu hỏi, câu trả lời và nguồn của phiên này sẽ bị xóa, không khôi phục được.': [
    'The questions, answers and sources in this chat will be deleted. This can’t be undone.',
    'この会話の質問、回答、出典が削除されます。元に戻すことはできません。',
  ],
  'Nội dung hỏi đáp': ['Conversation', '会話の内容'],
  'Hãy đặt câu hỏi về nội dung tài liệu này.': [
    'Ask a question about this document.',
    'このドキュメントの内容について質問してください。',
  ],
  'Hãy đặt câu hỏi về nội dung tài liệu trong phạm vi của phiên.': [
    'Ask a question about the documents in this chat.',
    'この会話の範囲にあるドキュメントについて質問してください。',
  ],
  'Câu hỏi': ['Questions', '質問'],
  'Đặt câu hỏi về tài liệu… (Enter để gửi, Shift+Enter xuống dòng)': [
    'Ask about your documents… (Enter to send, Shift+Enter for a new line)',
    'ドキュメントについて質問…（Enterで送信、Shift+Enterで改行）',
  ],
  'AI có thể sai, hãy kiểm tra nguồn.': [
    'AI can make mistakes. Check the sources.',
    'AIは間違えることがあります。出典を確認してください。',
  ],
  Gửi: ['Send', '送信'],
  Dừng: ['Stop', '停止'],
  'Gửi lại': ['Send again', '再送信'],
  'Đang trả lời…': ['Answering…', '回答中…'],
  'Đã có câu trả lời.': ['The answer is ready.', '回答が届きました。'],
  'Đã dừng câu “{question}”.': ['Stopped “{question}”.', '「{question}」を停止しました。'],
  '{n}/{max} ký tự, hãy rút ngắn câu hỏi.': [
    '{n}/{max} characters. Please shorten your question.',
    '{n}/{max}文字。質問を短くしてください。',
  ],
  Nguồn: ['Sources', '出典'],
  'Ẩn đoạn trích': ['Hide excerpts', '抜粋を隠す'],
  'Xem đoạn trích': ['Show excerpts', '抜粋を表示'],
  '{title} – trang {page}': ['{title} – page {page}', '{title} – {page}ページ'],
  '{title} · tr. {page}': ['{title} · p. {page}', '{title} · {page}ページ'],
  'Danh mục: {name}': ['Category: {name}', 'カテゴリ：{name}'],
  'Danh mục đã xóa': ['Deleted category', '削除されたカテゴリ'],

  // Danh mục
  'Sắp xếp tài liệu theo nhóm, tối đa 50 danh mục.': [
    'Group your documents, up to 50 categories.',
    'ドキュメントをグループに分けます（最大50カテゴリ）。',
  ],
  'Thêm danh mục': ['Add category', 'カテゴリを追加'],
  'Sửa danh mục': ['Edit category', 'カテゴリを編集'],
  'Sửa danh mục {name}': ['Edit category {name}', 'カテゴリ「{name}」を編集'],
  'Xóa danh mục': ['Delete category', 'カテゴリを削除'],
  'Xóa danh mục {name}': ['Delete category {name}', 'カテゴリ「{name}」を削除'],
  'Xóa danh mục?': ['Delete category?', 'カテゴリを削除しますか？'],
  'Đã xóa danh mục.': ['Category deleted.', 'カテゴリを削除しました。'],
  'Xóa “{name}”. {n} tài liệu sẽ chuyển về “Chưa phân loại”, không bị xóa.': [
    'Delete “{name}”. {n} {n|document|documents} will move to “Uncategorised” and will not be deleted.',
    '「{name}」を削除します。{n}件のドキュメントは削除されず、「未分類」に移動します。',
  ],
  'Vui lòng nhập tên danh mục': ['Enter a category name', 'カテゴリ名を入力してください'],
  'Đã lưu danh mục.': ['Category saved.', 'カテゴリを保存しました。'],
  'Đã tạo danh mục.': ['Category created.', 'カテゴリを作成しました。'],
  'Tên danh mục': ['Category name', 'カテゴリ名'],
  Màu: ['Colour', '色'],
  Chàm: ['Indigo', 'インディゴ'],
  'Xanh dương': ['Blue', '青'],
  'Xanh lơ': ['Cyan', 'シアン'],
  'Xanh lá': ['Green', '緑'],
  'Xanh mạ': ['Lime', '黄緑'],
  Vàng: ['Yellow', '黄'],
  Cam: ['Orange', 'オレンジ'],
  Đỏ: ['Red', '赤'],
  Hồng: ['Pink', 'ピンク'],
  Xám: ['Grey', 'グレー'],

  // Tìm kiếm
  'Tìm: {q}': ['Search: {q}', '検索：{q}'],
  'Tìm kiếm': ['Search', '検索'],
  'Tìm kiếm thông minh': ['Smart search', 'スマート検索'],
  'Tìm theo nội dung tài liệu…': ['Search inside your documents…', 'ドキュメントの内容で検索…'],
  'Nhập nội dung cần tìm vào ô tìm kiếm phía trên': [
    'Type what you are looking for in the search box above',
    '上の検索欄に探したい内容を入力してください',
  ],
  'Đang tìm…': ['Searching…', '検索中…'],
  'Không tìm thấy đoạn nào liên quan': ['No related passages found', '関連する文章が見つかりません'],
  'Thử diễn đạt khác, hoặc kiểm tra tài liệu đã xử lý xong (trạng thái Sẵn sàng) chưa.': [
    'Try different wording, or check that your documents have finished processing (status Ready).',
    '別の言い方を試すか、ドキュメントの処理が完了しているか（「準備完了」）を確認してください。',
  ],

  // Cài đặt
  'Hồ sơ': ['Profile', 'プロフィール'],
  'Email không sửa được': ['Your email can’t be changed', 'メールアドレスは変更できません'],
  'JPG hoặc PNG, tối đa 2 MB': ['JPG or PNG, up to 2 MB', 'JPGまたはPNG、2 MBまで'],
  'Chỉ nhận ảnh JPG hoặc PNG.': ['Only JPG and PNG images are accepted.', 'JPGまたはPNGの画像のみ使用できます。'],
  'Ảnh vượt quá 2 MB.': ['The image is larger than 2 MB.', '画像が2 MBを超えています。'],
  'Đã lưu hồ sơ.': ['Profile saved.', 'プロフィールを保存しました。'],
  'Ngôn ngữ AI': ['AI language', 'AIの言語'],
  'Dung lượng lưu trữ': ['Storage', 'ストレージ'],
  'Đã dùng {used} / {quota}': ['{used} of {quota} used', '{used} / {quota} 使用中'],
  'Dung lượng đã dùng': ['Storage used', '使用済みストレージ'],
  'Đổi mật khẩu': ['Change password', 'パスワードを変更'],
  'Mật khẩu hiện tại': ['Current password', '現在のパスワード'],
  'Mật khẩu mới': ['New password', '新しいパスワード'],
  'Nhập lại mật khẩu mới': ['Repeat new password', '新しいパスワード（確認）'],
  'Vui lòng nhập mật khẩu hiện tại': ['Enter your current password', '現在のパスワードを入力してください'],
  'Mật khẩu nhập lại không khớp': ['The passwords don’t match', 'パスワードが一致しません'],
  'Đã đổi mật khẩu.': ['Password changed.', 'パスワードを変更しました。'],

  // Wiki
  'Cập nhật wiki': ['Update wiki', 'Wikiを更新'],
  'Tải .zip': ['Download .zip', '.zipをダウンロード'],
  'Wiki chưa có trang nào': ['The wiki has no pages yet', 'Wikiにはまだページがありません'],
  'Bấm “Cập nhật wiki” để AI viết mỗi tài liệu sẵn sàng thành một trang, kèm mục lục.': [
    'Click “Update wiki” and AI will write a page for each ready document, plus an index.',
    '「Wikiを更新」を押すと、AIが準備完了の各ドキュメントを1ページにまとめ、目次も作成します。',
  ],
  'Không tìm thấy trang wiki này.': ['This wiki page was not found.', 'このWikiページは見つかりません。'],
  'Mục lục wiki': ['Wiki index', 'Wiki目次'],
  'Về mục lục': ['Back to index', '目次に戻る'],
  'Đã cập nhật wiki.': ['Wiki updated.', 'Wikiを更新しました。'],
  'AI đang bận hoặc đã hết lượt dùng nên wiki dừng giữa chừng. Các tài liệu còn lại sẽ được tạo ở lần cập nhật sau.': [
    'The AI is busy or your limit is used up, so the update stopped partway. The remaining documents will be written next time.',
    'AIが混雑しているか、利用上限に達したため、更新が途中で止まりました。残りのドキュメントは次回の更新で作成されます。',
  ],
  '{n} trang chưa tạo được, sẽ thử lại ở lần cập nhật sau.': [
    '{n} {n|page|pages} could not be written and will be tried again next time.',
    '{n}ページを作成できませんでした。次回の更新で再試行します。',
  ],
  'Lần cập nhật gần nhất không tạo được trang này; đang hiện bản cũ. Hãy cập nhật wiki lại sau.': [
    'The last update could not write this page, so the old version is shown. Try updating the wiki again later.',
    '前回の更新ではこのページを作成できなかったため、古い版を表示しています。後でもう一度Wikiを更新してください。',
  ],
  'Lần cập nhật gần nhất không tạo được trang này. Hãy cập nhật wiki lại sau.': [
    'The last update could not write this page. Try updating the wiki again later.',
    '前回の更新ではこのページを作成できませんでした。後でもう一度Wikiを更新してください。',
  ],
  'Lần tạo gần nhất bị lỗi': ['The last attempt failed', '前回の作成に失敗しました'],
  'Cập nhật lần cuối {time}': ['Last updated {time}', '最終更新：{time}'],
  'Chưa cập nhật lần nào': ['Never updated', 'まだ更新されていません'],
  '{n} tài liệu chưa có trong wiki': [
    '{n} {n|document|documents} not in the wiki yet',
    'Wikiに未登録のドキュメント{n}件',
  ],
  'Đang cập nhật {done}/{total} tài liệu…': [
    'Updating {done} of {total} {total|document|documents}…',
    '更新中 {done}/{total}件…',
  ],

  // Lỗi từ máy chủ: đúng từng chữ như common/ErrorCode.java
  'Dữ liệu chưa hợp lệ. Hãy sửa các trường được liệt kê rồi gửi lại.': [
    'Some of the data is invalid. Correct the listed fields and send again.',
    '入力内容に誤りがあります。該当する項目を修正して、もう一度送信してください。',
  ],
  'Yêu cầu sai cú pháp hoặc thiếu tham số. Hãy kiểm tra lại dữ liệu gửi lên.': [
    'The request is malformed or incomplete. Check the data you sent.',
    'リクエストの形式が正しくないか、項目が不足しています。送信内容を確認してください。',
  ],
  'Bạn chưa đăng nhập hoặc phiên đã hết hạn. Hãy đăng nhập lại.': [
    'You are not logged in or your session has expired. Please log in again.',
    'ログインしていないか、セッションの有効期限が切れています。もう一度ログインしてください。',
  ],
  'Bạn không có quyền thực hiện thao tác này.': [
    'You don’t have permission to do this.',
    'この操作を行う権限がありません。',
  ],
  'Không tìm thấy nội dung yêu cầu. Có thể nó đã bị xóa.': [
    'This item was not found. It may have been deleted.',
    '見つかりませんでした。削除された可能性があります。',
  ],
  'Đường dẫn này không hỗ trợ phương thức đã dùng.': [
    'This address doesn’t support the method used.',
    'このURLは使用されたメソッドに対応していません。',
  ],
  'Định dạng dữ liệu gửi lên không được hỗ trợ.': [
    'The format of the data sent is not supported.',
    '送信されたデータの形式には対応していません。',
  ],
  'File vượt quá 20 MB. Hãy nén hoặc tách file rồi tải lại.': [
    'The file is larger than 20 MB. Compress or split it and upload again.',
    'ファイルが20 MBを超えています。圧縮または分割して、もう一度アップロードしてください。',
  ],
  'Hệ thống gặp lỗi. Vui lòng thử lại sau.': [
    'Something went wrong on our side. Please try again later.',
    'システムエラーが発生しました。しばらくしてからもう一度お試しください。',
  ],
  'Email đã được sử dụng. Hãy đăng nhập hoặc dùng email khác.': [
    'This email is already in use. Log in or use another email.',
    'このメールアドレスは既に使用されています。ログインするか、別のメールアドレスを使用してください。',
  ],
  'Email hoặc mật khẩu không đúng.': [
    'Incorrect email or password.',
    'メールアドレスまたはパスワードが正しくありません。',
  ],
  'Đăng nhập tạm khóa vì sai mật khẩu 5 lần. Hãy thử lại sau 15 phút.': [
    'Login is locked after 5 wrong passwords. Try again in 15 minutes.',
    'パスワードを5回間違えたため、ログインがロックされました。15分後にもう一度お試しください。',
  ],
  'Chỉ hỗ trợ file PDF hoặc Word (.pdf, .docx, .doc), đúng định dạng theo đuôi file.': [
    'Only PDF and Word files (.pdf, .docx, .doc) are supported, and the content must match the extension.',
    'PDFとWord（.pdf、.docx、.doc）のみ対応しています。内容は拡張子と一致している必要があります。',
  ],
  'Tài liệu đã tồn tại trong thư viện. Bạn có thể vẫn tải lên hoặc hủy.': [
    'This document is already in your library. You can upload it anyway or cancel.',
    'このドキュメントは既にライブラリにあります。それでもアップロードするか、キャンセルできます。',
  ],
  'Dung lượng lưu trữ không đủ (tối đa 500 MB mỗi tài khoản). Hãy xóa bớt tài liệu rồi thử lại.': [
    'Not enough storage (500 MB per account). Delete some documents and try again.',
    'ストレージが足りません（1アカウント500 MBまで）。ドキュメントを削除して、もう一度お試しください。',
  ],
  'Tên danh mục đã tồn tại. Hãy chọn tên khác.': [
    'This category name already exists. Choose another one.',
    'このカテゴリ名は既にあります。別の名前を選んでください。',
  ],
  'Bạn đã đạt tối đa 50 danh mục. Hãy xóa bớt danh mục không dùng rồi thử lại.': [
    'You have reached the limit of 50 categories. Delete some you don’t use and try again.',
    'カテゴリ数が上限の50に達しました。使っていないカテゴリを削除して、もう一度お試しください。',
  ],
  'Chỉ xử lý lại được tài liệu đã xử lý xong hoặc bị lỗi. Hãy chờ tài liệu xử lý xong.': [
    'Only documents that are ready or failed can be processed again. Wait until processing finishes.',
    '再処理できるのは、処理が完了したか失敗したドキュメントだけです。処理が終わるまでお待ちください。',
  ],
  'Mỗi tài liệu chỉ xử lý lại được 3 lần trong một giờ. Hãy thử lại sau.': [
    'A document can be processed again at most 3 times an hour. Try again later.',
    '再処理は1つのドキュメントにつき1時間に3回までです。しばらくしてからお試しください。',
  ],
  'Bạn tìm kiếm quá nhanh. Hãy đợi một chút rồi thử lại.': [
    'You are searching too fast. Wait a moment and try again.',
    '検索の間隔が短すぎます。少し待ってからもう一度お試しください。',
  ],
  'Bạn đã dùng hết lượt AI hôm nay cho chức năng này. Lượt mới có từ 00:00 (giờ Việt Nam).': [
    'You have used today’s AI limit for this feature. It resets at 00:00 (Vietnam time).',
    'この機能の本日のAI利用上限に達しました。0:00（ベトナム時間）にリセットされます。',
  ],
  'Tài liệu này chưa có bản tóm tắt.': [
    'This document has no summary yet.',
    'このドキュメントの要約はまだありません。',
  ],
  'Phạm vi của phiên này không còn tài liệu nào sẵn sàng.': [
    'This chat no longer has any ready documents.',
    'この会話の範囲に、利用できるドキュメントがありません。',
  ],
  'Wiki đang được cập nhật. Hãy đợi lần này xong rồi thử lại.': [
    'The wiki is being updated. Wait until it finishes and try again.',
    'Wikiを更新中です。完了してからもう一度お試しください。',
  ],
  'Chưa có tài liệu nào sẵn sàng để tạo wiki.': [
    'No documents are ready for the wiki yet.',
    'Wikiを作成できるドキュメントがまだありません。',
  ],
  'Tài liệu chưa xử lý xong. Hãy đợi đến khi sẵn sàng rồi thử lại.': [
    'The document is still being processed. Try again when it is ready.',
    'ドキュメントの処理が終わっていません。準備が完了してからもう一度お試しください。',
  ],
  'AI đang bận, vui lòng thử lại sau.': [
    'The AI is busy. Please try again later.',
    'AIが混み合っています。しばらくしてからもう一度お試しください。',
  ],
  'Bạn đã nhập sai mật khẩu hiện tại quá nhiều lần. Hãy thử lại sau 15 phút.': [
    'You entered the wrong current password too many times. Try again in 15 minutes.',
    '現在のパスワードを何度も間違えました。15分後にもう一度お試しください。',
  ],

  // Lỗi của từng trường mà giao diện có hiện
  'Mật khẩu hiện tại không đúng': ['The current password is incorrect', '現在のパスワードが正しくありません'],
  'Mật khẩu quá dài, tối đa 72 byte': [
    'The password is too long, at most 72 bytes',
    'パスワードが長すぎます（72バイトまで）',
  ],
  'Mật khẩu phải có cả chữ và số': [
    'The password must contain both letters and numbers',
    'パスワードには文字と数字の両方を含めてください',
  ],
  'Các trang này không có chữ để tóm tắt': [
    'These pages have no text to summarise',
    'このページ範囲には要約できるテキストがありません',
  ],
  'Khoảng trang phải nằm trong 1–{last}': [
    'The page range must be within 1–{last}',
    'ページ範囲は1–{last}の間で指定してください',
  ],

  // Lỗi xử lý tài liệu: đúng từng chữ như processing/ProcessingError.java
  'PDF này là bản scan (không có lớp chữ), hiện chưa được hỗ trợ.': [
    'This PDF is a scan (no text layer), which is not supported yet.',
    'このPDFはスキャン画像（テキスト情報なし）のため、まだ対応していません。',
  ],
  'File được bảo vệ bằng mật khẩu. Hãy bỏ mật khẩu rồi tải lại.': [
    'The file is password-protected. Remove the password and upload it again.',
    'ファイルがパスワードで保護されています。パスワードを解除して、もう一度アップロードしてください。',
  ],
  'File bị hỏng nên không đọc được. Hãy kiểm tra file rồi tải lại.': [
    'The file is damaged and can’t be read. Check it and upload it again.',
    'ファイルが破損していて読み取れません。ファイルを確認して、もう一度アップロードしてください。',
  ],
  'Tài liệu không có chữ để đọc.': [
    'The document has no text to read.',
    'ドキュメントに読み取れるテキストがありません。',
  ],
  'Máy chủ chưa đọc được file Word. Hãy bấm “Xử lý lại” sau, hoặc tải lên bản PDF.': [
    'The server can’t read Word files right now. Click “Process again” later, or upload a PDF version.',
    '現在、サーバーでWordファイルを読み取れません。後で「再処理」を押すか、PDF版をアップロードしてください。',
  ],
  'Tài liệu vượt quá 300 trang. Hãy tách file rồi tải lại.': [
    'The document has more than 300 pages. Split it and upload again.',
    'ドキュメントが300ページを超えています。分割して、もう一度アップロードしてください。',
  ],
  'Tài liệu chứa quá nhiều chữ để xử lý. Hãy tách file rồi tải lại.': [
    'The document has too much text to process. Split it and upload again.',
    'テキストが多すぎて処理できません。ファイルを分割して、もう一度アップロードしてください。',
  ],
  'Chức năng AI đang không khả dụng nên tài liệu chưa xử lý xong. Hãy bấm “Xử lý lại” sau.': [
    'AI is unavailable, so processing did not finish. Click “Process again” later.',
    'AI機能が利用できないため、処理が完了していません。後で「再処理」を押してください。',
  ],
  'Việc xử lý bị gián đoạn. Hãy bấm “Xử lý lại”.': [
    'Processing was interrupted. Click “Process again”.',
    '処理が中断されました。「再処理」を押してください。',
  ],
  'Hệ thống gặp lỗi khi xử lý tài liệu. Hãy bấm “Xử lý lại” sau.': [
    'Something went wrong while processing the document. Click “Process again” later.',
    'ドキュメントの処理中にエラーが発生しました。後で「再処理」を押してください。',
  ],

  // Ôn tập
  'Ôn tập': ['Study', '復習'],
  'Thẻ ôn tập': ['Flashcards', '暗記カード'],
  'Thêm vào thẻ ôn tập': ['Add to flashcards', '暗記カードに追加'],
  'Không có câu nào mới, các câu này đã có thẻ.': [
    'Nothing new: these questions already have cards.',
    '新しい質問はありません。これらの質問のカードは作成済みです。',
  ],
  'Đã thêm {n} thẻ ôn tập.': ['Added {n} {n|flashcard|flashcards}.', '暗記カードを{n}枚追加しました。'],
  'Đã thêm {n} thẻ ôn tập, bỏ qua {skipped} câu vì trùng hoặc đã đủ 300 thẻ.': [
    'Added {n} {n|flashcard|flashcards}, skipped {skipped} (duplicates, or the 300-card limit was reached).',
    '暗記カードを{n}枚追加しました（{skipped}件は重複または上限300枚のため省略）。',
  ],
  'AI đang đặt câu hỏi, tài liệu dài có thể mất vài phút…': [
    'AI is writing questions. Long documents can take a few minutes…',
    'AIが質問を作成しています。長いドキュメントは数分かかることがあります…',
  ],
  'Chưa có thẻ ôn tập. AI đặt câu hỏi từ tài liệu, bạn tự nhớ lại rồi lật thẻ; câu nào nhớ tốt sẽ được hỏi lại thưa dần.':
    [
      'No flashcards yet. AI writes questions from the document; you recall the answer, then flip the card. Questions you know well come back less and less often.',
      '暗記カードはまだありません。AIがドキュメントから質問を作成します。答えを思い出してからカードをめくってください。よく覚えている質問ほど、出題の間隔が長くなります。',
    ],
  'Ôn {n} thẻ': ['Review {n} {n|card|cards}', '{n}枚を復習'],
  'Tạo thẻ bằng AI': ['Create cards with AI', 'AIでカードを作成'],
  'Tạo thẻ': ['Create cards', 'カードを作成'],
  'Tự thêm thẻ': ['Add a card', 'カードを追加'],
  'Xuất cho Anki': ['Export for Anki', 'Anki用に書き出す'],
  'Cần ôn hôm nay': ['Due today', '今日復習'],
  'Ôn lại {date}': ['Next review {date}', '次回 {date}'],
  'Sửa thẻ: {question}': ['Edit card: {question}', 'カードを編集：{question}'],
  'Xóa thẻ: {question}': ['Delete card: {question}', 'カードを削除：{question}'],
  'Sửa thẻ': ['Edit card', 'カードを編集'],
  'Xóa thẻ?': ['Delete this card?', 'このカードを削除しますか？'],
  'Xóa thẻ': ['Delete card', 'カードを削除'],
  'Đã xóa thẻ.': ['Card deleted.', 'カードを削除しました。'],
  'Đã lưu thẻ.': ['Card saved.', 'カードを保存しました。'],
  'Đã thêm thẻ.': ['Card added.', 'カードを追加しました。'],
  'Mỗi lần được tối đa 10 câu mới, tính một lượt tóm tắt trong ngày. Bỏ trống số trang là cả tài liệu.': [
    'Each run adds up to 10 new questions and uses one of today’s summary turns. Leave the pages empty for the whole document.',
    '1回につき最大10問を追加し、本日の要約回数を1回使います。ページを空欄にすると全体が対象です。',
  ],
  'Vui lòng nhập cả câu hỏi và đáp án': ['Enter both a question and an answer', '質問と答えを両方入力してください'],
  'Câu hỏi của thẻ': ['Question', '質問文'],
  'Trang nguồn (không bắt buộc)': ['Source page (optional)', '出典ページ（任意）'],
  Quên: ['Forgot', '忘れた'],
  Khó: ['Hard', '難しい'],
  Nhớ: ['Good', '覚えた'],
  Dễ: ['Easy', '簡単'],
  'Hết thẻ cần ôn hôm nay': ['No more cards due today', '今日のカードはすべて終わりました'],
  'Bạn vừa ôn {n} lượt.': ['You just did {n} {n|review|reviews}.', '{n}回復習しました。'],
  'Về trang Ôn tập': ['Back to Study', '復習ページへ戻る'],
  'Tiến độ ôn: đã chấm {done}, còn {left} thẻ': [
    'Review progress: {done} graded, {left} left',
    '復習の進み具合：評価済み{done}、残り{left}枚',
  ],
  'Còn {n}': ['{n} left', '残り{n}'],
  'Dừng ôn': ['Stop reviewing', '復習をやめる'],
  'Xem trang {page} trong tài liệu': ['See page {page} in the document', 'ドキュメントの{page}ページを見る'],
  'Hiện đáp án': ['Show answer', '答えを表示'],
  'Bạn nhớ câu này thế nào?': ['How well did you remember?', 'どのくらい覚えていましたか？'],
  'hỏi lại hôm nay': ['again today', '今日もう一度'],
  'sau {n} ngày': ['in {n} {n|day|days}', '{n}日後'],
  'Phím cách để lật thẻ, phím 1–4 để chấm.': [
    'Press Space to flip the card, 1–4 to grade it.',
    'スペースキーでカードをめくり、1～4キーで評価します。',
  ],
  'Chưa có thẻ ôn tập nào.': ['No flashcards yet.', '暗記カードはまだありません。'],
  'Mở một tài liệu, chọn mục “Thẻ ôn tập” rồi để AI đặt câu hỏi từ nội dung tài liệu.': [
    'Open a document, choose “Flashcards”, and let AI write questions from its content.',
    'ドキュメントを開いて「暗記カード」を選ぶと、AIが内容から質問を作成します。',
  ],
  '{n} thẻ cần ôn hôm nay': ['{n} {n|card|cards} due today', '今日復習するカード：{n}枚'],
  'Hôm nay đã ôn xong': ['All done for today', '今日の復習は完了です'],
  '{n} ngày liên tiếp': ['{n}-day streak', '{n}日連続'],
  'Hôm nay đã chấm {n} lượt': ['{n} {n|review|reviews} today', '今日の復習：{n}回'],
  'Bắt đầu ôn': ['Start reviewing', '復習を始める'],
  'Lịch ôn 7 ngày tới': ['Next 7 days', '今後7日間の予定'],
  'Theo tài liệu': ['By document', 'ドキュメント別'],
  '{n} thẻ': ['{n} {n|card|cards}', '{n}枚'],
  'Đã ôn xong': ['Done', '完了'],
  'Số trang phải nằm trong 1–{last}': ['The page must be within 1–{last}', 'ページは1～{last}の範囲で指定してください'],
  'Tài liệu này đã có tối đa 300 thẻ ôn tập. Hãy xóa bớt thẻ rồi thử lại.': [
    'This document already has the maximum of 300 flashcards. Delete some and try again.',
    'このドキュメントの暗記カードは上限の300枚に達しています。カードを減らして、もう一度お試しください。',
  ],

  'Thẻ này đã bị xóa nên được bỏ qua.': [
    'This card was deleted, so it was skipped.',
    'このカードは削除されたため、スキップしました。',
  ],
  // PDF scan
  'PDF scan': ['Scanned PDF', 'スキャンPDF'],
  'Chữ do máy nhận dạng từ bản scan nên có thể sai vài chỗ. Hãy đối chiếu với hình trên trang.': [
    'The text was recognised from a scan, so it may contain a few mistakes. Check it against the page image.',
    'スキャン画像から文字認識したテキストのため、誤りが含まれることがあります。ページの画像と照らし合わせてください。',
  ],
  'Tải bản có chữ': ['Download searchable PDF', 'テキスト付きPDFをダウンロード'],
  'có chữ': ['searchable', 'テキスト付き'],
  'Không nhận dạng được chữ trong bản scan này. Hãy quét lại với độ phân giải 300 dpi rồi tải lên.': [
    'The text in this scan couldn’t be recognised. Scan it again at 300 dpi and upload it.',
    'このスキャンの文字を認識できませんでした。300 dpiでスキャンし直して、アップロードしてください。',
  ],
  'Bản scan dài quá 50 trang nên chưa nhận dạng chữ được. Hãy tách file rồi tải lại.': [
    'This scan has more than 50 pages, so its text can’t be recognised. Split the file and upload it again.',
    'スキャンが50ページを超えているため、文字認識できません。ファイルを分割して、もう一度アップロードしてください。',
  ],
  'Máy chủ chưa nhận dạng được chữ trong bản scan. Hãy bấm “Xử lý lại” sau.': [
    'The server can’t recognise text in scans right now. Click “Process again” later.',
    '現在、サーバーでスキャンの文字認識ができません。後で「再処理」を押してください。',
  ],
} as const satisfies Record<string, readonly [en: string, ja: string]>

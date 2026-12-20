package model;

/**
 * ユーザーマスタ1行分のModel。
 *
 * user_master.usersテーブルの各カラムと対応し、
 * ログイン候補、ユーザー一覧、ユーザー登録・更新画面で使用する。
 */
public class UserInfo {

	private int id;             // DBカラム：id。更新・削除・CSV出力対象を特定する主キー
	private String userid;      // DBカラム：userid。ログイン用ユーザーID
	private String department;  // DBカラム：department。所属部署
	private String name;        // DBカラム：name。作業者名・表示名
	private String pin;         // DBカラム：pin。ログイン用PIN
	private String authority;   // DBカラム：authority。管理者・承認者・作業者などの権限
	private String condition;   // DBカラム：condition。有効・無効などの状態

	public UserInfo() {
	}

	public UserInfo(String userid, String department, String name, String pin, String authority, String condition) {
		this.userid = userid;
		this.department = department;
		this.name = name;
		this.pin = pin;
		this.authority = authority;
		this.condition = condition;
	}

	public UserInfo(int id, String userid, String department, String name, String pin, String authority, String condition) {
		this(userid, department, name, pin, authority, condition);
		this.id = id;
	}

	public int getId() {
		return id;
	}

	public void setId(int id) {
		this.id = id;
	}

	public String getUserid() {
		return userid;
	}

	public void setUserid(String userid) {
		this.userid = userid;
	}

	public String getDepartment() {
		return department;
	}

	public void setDepartment(String department) {
		this.department = department;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getPin() {
		return pin;
	}

	public void setPin(String pin) {
		this.pin = pin;
	}

	public String getAuthority() {
		return authority;
	}

	public void setAuthority(String authority) {
		this.authority = authority;
	}

	public String getCondition() {
		return condition;
	}

	public void setCondition(String condition) {
		this.condition = condition;
	}
}

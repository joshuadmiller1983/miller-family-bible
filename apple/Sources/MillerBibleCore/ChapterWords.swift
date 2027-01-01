public enum ChapterWords {
    public static func chapter(_ number: Int) -> String { "Chapter \(words(number))" }
    public static func verse(_ number: Int) -> String { "Verse \(words(number))" }

    public static func words(_ number: Int) -> String {
        let ones = ["", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
                    "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"]
        let tens = ["", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"]
        if number < 20 { return ones[number] }
        if number < 100 {
            let unit = number % 10
            return unit == 0 ? tens[number / 10] : "\(tens[number / 10]) \(ones[unit])"
        }
        let rest = number - 100
        return rest == 0 ? "One Hundred" : "One Hundred \(words(rest))"
    }
}

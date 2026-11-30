module ClockroveReleaseNotes
  MAX_CHARS = 500
  FALLBACK = 'Maintenance release.'

  # Builds Play "what's new" text from commit subjects. Supply reads this from
  # fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt.
  def self.from_subjects(subjects)
    lines = Array(subjects).map { |subject| normalize(subject) }.reject(&:empty?).uniq
    return FALLBACK if lines.empty?

    note = +''
    lines.each do |subject|
      line = "- #{subject}"
      remaining = MAX_CHARS - note.length - (note.empty? ? 0 : 1)
      if line.length <= remaining
        note = note.empty? ? line : "#{note}\n#{line}"
      elsif note.empty?
        note = line[0, MAX_CHARS].rstrip
      end
      break if note.length >= MAX_CHARS
    end
    note
  end

  def self.normalize(subject)
    subject.to_s.gsub(/\s+/, ' ').strip
  end
  private_class_method :normalize
end

module ClockroveVersioning
  MAX_CODE = 2_100_000_000
  EPOCH = Time.utc(2020, 1, 1).to_i

  def self.next_code(published, now: Time.now.to_i)
    codes = published.map { |value| Integer(value) }
    raise 'Invalid published version code' if codes.any?(&:negative?)
    candidate = [(codes.max || 0) + 1, now - EPOCH, 1].max
    raise 'Android versionCode capacity exceeded' if candidate > MAX_CODE
    candidate
  end

  def self.production_name(tag)
    match = /\Av((?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*))\z/.match(tag)
    raise 'Production tags must be vMAJOR.MINOR.PATCH' unless match
    match[1]
  end

  CLOSED_TESTING_SERIES = /\A0\.2\.([1-9][0-9]*)\z/

  # Closed testing uses an automated 0.2.N series beginning at 0.2.1, derived
  # from the version names already published on Play.
  def self.next_closed_testing_name(published_names)
    patches = Array(published_names).filter_map do |name|
      match = CLOSED_TESTING_SERIES.match(name.to_s)
      Integer(match[1]) if match
    end
    "0.2.#{(patches.max || 0) + 1}"
  end
end

module ClockroveVersioning
  MAX_CODE = 2_100_000_000

  # Play requires every new versionCode to be greater than all previously
  # uploaded versionCodes. Start at 1 for a fresh package; otherwise use the
  # last published code + 1. No time-based floor is added.
  def self.next_code(published)
    codes = published.map { |value| Integer(value) }
    raise 'Invalid published version code' if codes.any?(&:negative?)
    candidate = (codes.max || 0) + 1
    raise 'Android versionCode capacity exceeded' if candidate > MAX_CODE
    candidate
  end

  def self.production_name(tag)
    match = /\Av((?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*))\z/.match(tag)
    raise 'Production tags must be vMAJOR.MINOR.PATCH' unless match
    match[1]
  end

  OPEN_TESTING_SERIES = /\A1\.0\.(0|[1-9][0-9]*)\z/

  # Open testing starts at 1.0.0 for the first public release, then advances
  # through the 1.0.N series from names already published on Play.
  def self.next_open_testing_name(published_names)
    patches = Array(published_names).filter_map do |name|
      match = OPEN_TESTING_SERIES.match(name.to_s)
      Integer(match[1]) if match
    end
    "1.0.#{(patches.max || -1) + 1}"
  end
end

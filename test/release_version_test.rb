require_relative '../fastlane/release_notes'
require_relative '../fastlane/versioning'

def expect(value, expected)
  raise "Expected #{expected.inspect}, got #{value.inspect}" unless value == expected
end

def rejects
  begin
    yield
  rescue RuntimeError, ArgumentError
    return
  end
  raise 'Expected invalid version to be rejected'
end

v = ClockroveVersioning
expect(v.next_code([]), 1)
expect(v.next_code([1]), 2)
expect(v.next_code([200, '250']), 251)
# A retry uses the just-published code as its floor even in the same second.
expect(v.next_code([100]), 101)
expect(v.next_code([219_512_456]), 219_512_457)
rejects { v.next_code([v::MAX_CODE]) }
rejects { v.next_code(['not-a-code']) }
rejects { v.next_code([-1]) }
expect(v.production_name('v1.2.3'), '1.2.3')
expect(v.production_name('v1.0.0'), '1.0.0')
%w[1.2.3 v01.2.3 v1.2 v1.2.3-beta].each { |tag| rejects { v.production_name(tag) } }
expect(v.next_open_testing_name([]), '1.0.0')
expect(v.next_open_testing_name(['0.1.0-internal.9.1', '0.2.1', nil]), '1.0.0')
expect(v.next_open_testing_name(['0.2.20', '1.0.0', nil]), '1.0.1')
expect(v.next_open_testing_name(['1.0.1', '1.0.7', '0.3.1']), '1.0.8')

n = ClockroveReleaseNotes
expect(n.from_subjects([]), n::FALLBACK)
expect(n.from_subjects(["  Show  samples\n"]), '- Show samples')
expect(n.from_subjects(["Fix A", "Fix A", "Fix B"]), "- Fix A\n- Fix B")
long = n.from_subjects(["x" * 600])
expect(long.length, n::MAX_CHARS)
expect(long.start_with?('- '), true)
capped = n.from_subjects(["a" * 200, "b" * 200, "c" * 300])
expect(capped.length <= n::MAX_CHARS, true)
expect(capped, "- #{'a' * 200}\n- #{'b' * 200}")
puts 'Release version, tag and release-note tests passed'

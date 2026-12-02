import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { playAchievementSound, resetAchievementSound, unlockAchievementSound } from '~/composables/useAchievements'

type FakeOscillator = { type: string, frequency: { value: number }, connect: () => void, start: ReturnType<typeof vi.fn>, stop: ReturnType<typeof vi.fn> }

// Web Audio does not exist in the test DOM: a stand-in records what would be played
class FakeAudioContext {
  static instances: FakeAudioContext[] = []
  state = 'running'
  currentTime = 0
  destination = {}
  oscillators: FakeOscillator[] = []
  resume = vi.fn(() => Promise.resolve())
  constructor() {
    FakeAudioContext.instances.push(this)
  }

  createGain() {
    return { gain: { value: 0, setValueAtTime: vi.fn(), exponentialRampToValueAtTime: vi.fn() }, connect: vi.fn() }
  }

  createOscillator() {
    const oscillator = { type: '', frequency: { value: 0 }, connect: vi.fn(), start: vi.fn(), stop: vi.fn() }
    this.oscillators.push(oscillator)
    return oscillator
  }
}

describe('trophy sound', () => {
  beforeEach(() => {
    resetAchievementSound()
    FakeAudioContext.instances = []
    ;(window as any).AudioContext = FakeAudioContext
  })

  afterEach(() => {
    resetAchievementSound()
    delete (window as any).AudioContext
  })

  it('plays a chime that gets longer the rarer the trophy is', () => {
    const notes = (['COMMON', 'UNCOMMON', 'RARE', 'ULTRA_RARE'] as const).map((rarity) => {
      resetAchievementSound()
      expect(playAchievementSound(rarity)).toBe(true)
      const context = FakeAudioContext.instances.at(-1)!
      context.oscillators.forEach(oscillator => expect(oscillator.start).toHaveBeenCalled())
      context.oscillators.forEach(oscillator => expect(oscillator.stop).toHaveBeenCalled())
      return context.oscillators.length
    })
    expect(notes).toEqual([2, 3, 4, 8])
  })

  it('climbs to a higher note for rarer trophies', () => {
    playAchievementSound('COMMON')
    const common = Math.max(...FakeAudioContext.instances[0]!.oscillators.map(oscillator => oscillator.frequency.value))
    playAchievementSound('ULTRA_RARE')
    const ultraRare = Math.max(...FakeAudioContext.instances[0]!.oscillators.slice(2).map(oscillator => oscillator.frequency.value))
    expect(ultraRare).toBeGreaterThan(common)
  })

  it('reuses one audio context and wakes it when the browser suspended it', () => {
    playAchievementSound('RARE')
    const context = FakeAudioContext.instances[0]!
    context.state = 'suspended'
    playAchievementSound('RARE')
    expect(FakeAudioContext.instances).toHaveLength(1)
    expect(context.resume).toHaveBeenCalled()
  })

  it('prepares the sound with the first interaction', () => {
    unlockAchievementSound()
    expect(FakeAudioContext.instances).toHaveLength(0)
    window.dispatchEvent(new Event('pointerdown'))
    expect(FakeAudioContext.instances).toHaveLength(1)
    expect(FakeAudioContext.instances[0]!.resume).toHaveBeenCalled()
    // only once
    window.dispatchEvent(new Event('keydown'))
    expect(FakeAudioContext.instances).toHaveLength(1)
  })

  it('stays silent without Web Audio', () => {
    delete (window as any).AudioContext
    expect(playAchievementSound('COMMON')).toBe(false)
  })

  it('stays silent when the browser refuses the audio context', () => {
    ;(window as any).AudioContext = class { constructor() { throw new Error('not allowed') } }
    expect(playAchievementSound('COMMON')).toBe(false)
  })
})
